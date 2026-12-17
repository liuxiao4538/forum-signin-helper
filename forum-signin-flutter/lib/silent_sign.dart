/// 静默签到服务：用后台无界面 WebView（HeadlessInAppWebView）加载签到页，
/// 注入站点 Cookie，按录制脚本逐步填字/点击，全程不弹页面给用户。
///
/// 合规边界：只操作脚本里用户显式录制过的元素；不绕过验证码/滑块/WAF，
/// 不模拟广告，不刷分。遇到需要人工的环节，结果里如实标注，不假装成功。
import 'dart:async';
import 'dart:convert';
import 'package:flutter_inappwebview/flutter_inappwebview.dart' hide Storage;
import 'models.dart';
import 'storage.dart' as store;

/// 单步执行结果
class SilentStepResult {
  final String label;
  final bool ok;
  final String msg;
  SilentStepResult(this.label, this.ok, this.msg);
}

/// 静默签到总结果
class SilentSignResult {
  final bool ran; // 是否真正执行了（false=前提不满足，如无脚本/无Cookie）
  final String reason; // ran=false 时的原因
  final List<SilentStepResult> steps;
  SilentSignResult({
    required this.ran,
    this.reason = '',
    List<SilentStepResult>? steps,
  }) : steps = steps ?? <SilentStepResult>[];

  bool get allOk => ran && steps.isNotEmpty && steps.every((s) => s.ok);
  int get okCount => steps.where((s) => s.ok).length;
}

class SilentSignService {
  /// 执行静默签到。返回运行结果；不抛异常（内部兜底）。
  static Future<SilentSignResult> run(Site site) async {
    final script = store.Storage.loadScript(site.code);
    if (script.steps.isEmpty) {
      return SilentSignResult(ran: false, reason: '本站还没有录制签到脚本');
    }
    final target = site.signInUrl.isNotEmpty ? site.signInUrl : site.url;
    final uri = Uri.tryParse(target);
    if (uri == null) {
      return SilentSignResult(ran: false, reason: '签到网址无效：$target');
    }

    final results = <SilentStepResult>[];
    final completer = Completer<void>();
    bool finished = false;
    HeadlessInAppWebView? headless;

    Future<void> finish() async {
      if (finished) return;
      finished = true;
      try {
        await headless?.dispose();
      } catch (_) {}
      if (!completer.isCompleted) completer.complete();
    }

    InAppWebViewController? pageCtrl;
    headless = HeadlessInAppWebView(
      onWebViewCreated: (c) => pageCtrl = c,
      initialOptions: InAppWebViewGroupOptions(
        crossPlatform: InAppWebViewOptions(
          javaScriptEnabled: true,
          useShouldOverrideUrlLoading: false,
        ),
        android: AndroidInAppWebViewOptions(
          domStorageEnabled: true,
          useHybridComposition: true,
        ),
      ),
      onLoadStop: (controller, url) async {
        // 只执行一次：首屏加载完成后开始重放
        if (results.isNotEmpty || finished) return;
        // 重定向到登录页提示：静默模式不处理登录/验证码，需先网页登录或导入 Cookie
        final finalHost = url?.host ?? '';
        if (finalHost.isNotEmpty && finalHost != uri.host) {
          results.add(SilentStepResult(
            '页面跳转',
            false,
            '被重定向到 $finalHost，可能未登录；请先在 App 内登录或导入该站 Cookie 后再静默签到。',
          ));
          await finish();
          return;
        }
        try {
          await controller.evaluateJavascript(source: _cssHelpers);
          var emojiApplied = false;
          for (var i = 0; i < script.steps.length; i++) {
            final s = script.steps[i];
            // 表情步骤：站点页选中了真实抓取的表情时，只点它一次
            // （兼容用「点击」录制的 img 步骤：看 kind 或 tag）
            String selector = s.selector;
            final isEmojiStep = s.kind == StepKind.emoji ||
                (s.action == StepAction.click && s.tag.toLowerCase() == 'img');
            if (isEmojiStep && site.mood.isNotEmpty) {
              final match =
                  site.emojiList.where((e) => e.label == site.mood).toList();
              if (match.isNotEmpty) {
                if (emojiApplied) continue;
                selector = match.first.selector;
                emojiApplied = true;
              }
            }
            if (s.delayMs > 0) {
              await Future.delayed(Duration(milliseconds: s.delayMs));
            }
            // 填文本留空按 {message} 处理（兼容旧脚本）
            final raw =
                (s.action == StepAction.fillText && s.value.trim().isEmpty)
                    ? '{message}'
                    : s.value;
            final value = _resolveValue(raw, site);
            final js = _jsApply(s.action, selector, value);
            final res = await controller.evaluateJavascript(source: js);
            Map<String, dynamic>? m;
            if (res is Map) {
              m = Map<String, dynamic>.from(res);
            } else if (res is String) {
              try {
                m = Map<String, dynamic>.from(jsonDecode(res));
              } catch (_) {}
            }
            final ok = m?['ok'] == true;
            results.add(SilentStepResult(
              s.label.isNotEmpty ? s.label : '第${i + 1}步',
              ok,
              (m?['msg'] as String?) ?? (ok ? '成功' : '失败'),
            ));
          }
        } catch (e) {
          results.add(SilentStepResult('执行异常', false, e.toString()));
        }
        await finish();
      },
      onLoadError: (controller, url, code, message) async {
        results.add(SilentStepResult('页面加载失败', false, message));
        await finish();
      },
    );

    try {
      await headless.run();
      // WebView 环境就绪后再注入 Cookie，确保目标页加载时带上登录态
      if (site.cookie.trim().isNotEmpty) {
        await _injectCookie(uri, site.cookie);
      }
      // 加载签到页（onLoadStop 中按脚本重放）
      await pageCtrl?.loadUrl(urlRequest: URLRequest(url: uri));
      // 超时保护：15 秒后强制结束，避免后台 WebView 卡死
      await completer.future.timeout(
        const Duration(seconds: 15),
        onTimeout: () => finish(),
      );
    } catch (e) {
      results.add(SilentStepResult('启动失败', false, e.toString()));
      await finish();
    }

    return SilentSignResult(ran: true, steps: results);
  }

  static Future<void> _injectCookie(Uri uri, String raw) async {
    final cm = CookieManager.instance();
    var text = raw.trim();
    if (text.toLowerCase().startsWith('cookie:')) text = text.substring(7);
    for (final part in text.split(RegExp(r'[;\n\r]'))) {
      final seg = part.trim();
      if (seg.isEmpty || !seg.contains('=')) continue;
      final idx = seg.indexOf('=');
      final name = seg.substring(0, idx).trim();
      final value = seg.substring(idx + 1).trim();
      if (name.isEmpty || value.isEmpty) continue;
      try {
        await cm.setCookie(url: uri, name: name, value: value);
      } catch (_) {}
    }
  }

  static String _resolveValue(String raw, Site site) {
    if (!store.Storage.fillTextEnabled) return raw;
    var out = raw;
    if (out.contains('{mood}')) {
      out = out.replaceAll('{mood}', site.mood.isNotEmpty ? site.mood : '开心');
    }
    if (out.contains('{message}')) {
      final msg = site.message.isNotEmpty ? site.message : store.Storage.globalMessage;
      out = out.replaceAll('{message}', msg);
    }
    return out;
  }

  static const String _cssHelpers = r'''
    window.__fsCssEsc = function(v){
      return (window.CSS && CSS.escape) ? CSS.escape(String(v)) : String(v).replace(/([^a-zA-Z0-9_\-])/g,'\\$1');
    };
    window.__fsPath = function(el){
      if(!el || el.nodeType!==1) return '';
      if(el.id) return '#'+window.__fsCssEsc(el.id);
      var parts=[]; var cur=el;
      while(cur && cur.nodeType===1 && cur.tagName.toLowerCase()!=='html'){
        var seg=cur.tagName.toLowerCase();
        if(cur.id){ parts.unshift('#'+window.__fsCssEsc(cur.id)); break; }
        var p=cur.parentElement; var nth=1;
        if(p){
          var sibs=Array.prototype.slice.call(p.children).filter(function(x){return x.tagName===cur.tagName;});
          if(sibs.length>1) nth=sibs.indexOf(cur)+1;
        }
        if(nth>1) seg+=':nth-of-type('+nth+')';
        parts.unshift(seg); cur=p;
      }
      return parts.join(' > ');
    };
  ''';

  static String _jsApply(StepAction action, String selector, String value) {
    final sel = jsonEncode(selector);
    final val = jsonEncode(value);
    if (action == StepAction.fillText) {
      return '''
      (function(){
        var sel=$sel, val=$val, el;
        try { el = document.querySelector(sel); } catch(e){ return {ok:false,msg:'选择器无效'}; }
        if(!el) return {ok:false,msg:'未找到元素'};
        try {
          var proto = el.tagName==='TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
          var setter = Object.getOwnPropertyDescriptor(proto,'value');
          if(setter && setter.set) setter.set.call(el, val); else el.value = val;
          el.dispatchEvent(new Event('input',{bubbles:true}));
          el.dispatchEvent(new Event('change',{bubbles:true}));
          return {ok:true,msg:'已填文本'};
        } catch(e){ return {ok:false,msg:'填充失败'}; }
      })();
      ''';
    }
    return '''
    (function(){
      var sel=$sel, el;
      try { el = document.querySelector(sel); } catch(e){ return {ok:false,msg:'选择器无效'}; }
      if(!el) return {ok:false,msg:'未找到元素'};
      try { el.click(); return {ok:true,msg:'已点击'}; }
      catch(e){ return {ok:false,msg:'点击失败'}; }
    })();
    ''';
  }
}
