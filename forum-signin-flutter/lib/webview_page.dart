/// WebView + 可视化框选录制器（本版核心）
/// 合规边界：只读取/填充用户显式选中的网页元素，不绕过验证码/滑块/WAF，
/// 不模拟广告观看，不刷分。遇到需要人工处理的环节由用户自己操作。
import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_inappwebview/flutter_inappwebview.dart' hide Storage;
import 'models.dart';
import 'storage.dart' as store;

class WebViewPage extends StatefulWidget {
  final Site site;
  final bool startAtSignIn;
  // 自动签到：页面加载完成后自动重放脚本（不绕过验证码/滑块，需人工的仍人工）
  final bool autoReplay;
  final String mood; // 替换脚本里的 {mood}
  final String message; // 替换脚本里的 {message}
  const WebViewPage({
    Key? key,
    required this.site,
    this.startAtSignIn = false,
    this.autoReplay = false,
    this.mood = '',
    this.message = '',
  }) : super(key: key);

  @override
  State<WebViewPage> createState() => _WebViewPageState();
}

class _WebViewPageState extends State<WebViewPage> {
  InAppWebViewController? _ctrl;
  bool _recording = false;
  bool _replaying = false;
  SignScript _script = SignScript(siteCode: '');
  final List<String> _logs = <String>[];
  Map<String, dynamic>? _picked; // 最近点中的元素信息
  double _progress = 0;
  bool _autoReplayAttempted = false;
  String get _initialUrl =>
      widget.startAtSignIn && widget.site.signInUrl.isNotEmpty
          ? widget.site.signInUrl
          : widget.site.url;

  @override
  void initState() {
    super.initState();
    _script = store.Storage.loadScript(widget.site.code);
    _log('打开 ${widget.site.name}：$_initialUrl');
  }

  void _log(String s) {
    final t = DateTime.now().toLocal().toString().substring(10, 19);
    setState(() => _logs.add('[$t] $s'));
  }

  // ---------- JS 片段 ----------
  // 生成稳定 CSS 选择器：优先 #id，否则自底向上拼 tag:nth-of-type 路径
  static const String _jsHelpers = r'''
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
        parts.unshift(seg);
        cur=p;
      }
      return parts.join(' > ');
    };
  ''';

  // 进入选择模式：捕获阶段监听点击，阻止跳转/提交，高亮并把元素信息回传 Flutter
  static const String _jsStartPicker = r'''
    (function(){
      if(window.__fsPickerOff) window.__fsPickerOff();
      var meaningful = function(n){
        return n && n.nodeType===1 && /^(input|textarea|select|button|a)$/i.test(n.tagName);
      };
      var absUrl = function(u){
        if(!u) return '';
        try { return new URL(u, location.href).href; } catch(e){ return u; }
      };
      var imgName = function(img){
        var a = (img.getAttribute('alt')||'').trim();
        var t = (img.getAttribute('title')||'').trim();
        if(a && a.toLowerCase()!=='img') return a;
        if(t && t.toLowerCase()!=='img') return t;
        // 常见论坛表情结构：<span><img>奋斗</span>，从父元素短文本取名字
        var host = img.parentElement;
        if(host){
          var s = ((host.innerText||host.textContent||'')+'').trim().replace(/\s+/g,' ');
          if(s && s.length<=12 && s.toLowerCase()!=='img') return s;
          var m = s.match(/[\u4e00-\u9fa5A-Za-z0-9]{1,6}/);
          if(m && m[0] && m[0].toLowerCase()!=='img') return m[0];
        }
        var f = (img.src||'').split('/').pop().split('?')[0].replace(/\.[a-z0-9]+$/i,'');
        return f || '';
      };
      var handler = function(ev){
        var target = ev.target;
        var el = target;
        var tagL = (el.tagName||'').toLowerCase();
        // 表情图片：点到 img 时保留 img 本身，向上找最近的 img 作为表情元素
        if(tagL!=='img' && el.closest){
          var img = el.closest('img') || (el.querySelector ? el.querySelector('img') : null);
          if(img) el = img;
        }
        if((el.tagName||'').toLowerCase()!=='img' && !meaningful(el) && el.closest){
          el = el.closest('input,textarea,select,button,a,[role=button],label') || el;
        }
        ev.preventDefault(); ev.stopPropagation();
        var prev = el.style.outline;
        el.style.outline = '3px solid #4f8cff';
        setTimeout(function(){ el.style.outline = prev; }, 1400);
        var tagNow = (el.tagName||'').toLowerCase();
        var info = {
          tag: tagNow,
          type: (el.getAttribute('type')||'').toLowerCase(),
          id: el.id || '',
          name: el.getAttribute('name') || '',
          value: (el.value!=null ? String(el.value) : ''),
          placeholder: el.getAttribute('placeholder') || '',
          text: ((el.innerText||el.textContent||'')+'').trim().substring(0,80),
          imgSrc: tagNow==='img' ? absUrl(el.src||'') : '',
          imgAlt: tagNow==='img' ? (el.getAttribute('alt')||el.getAttribute('title')||'') : '',
          imgLabel: tagNow==='img' ? imgName(el) : '',
          selector: window.__fsPath(el)
        };
        window.flutter_inappwebview.callHandler('fsPicked', info);
      };
      document.addEventListener('click', handler, true);
      window.__fsPickerOff = function(){ document.removeEventListener('click', handler, true); window.__fsPickerOff=null; };
    })();
  ''';

  static const String _jsStopPicker = r'''
    (function(){ if(window.__fsPickerOff){ window.__fsPickerOff(); } })();
  ''';

  /// 对单个选择器执行动作，返回 Map 结果
  String _jsApply(StepAction action, String selector, String value) {
    final sel = jsonEncode(selector);
    final val = jsonEncode(value);
    if (action == StepAction.fillText) {
      return '''
      (function(){
        var sel=$sel, val=$val;
        var el;
        try { el = document.querySelector(sel); } catch(e){ return {ok:false,msg:'选择器无效:'+e.message}; }
        if(!el) return {ok:false,msg:'未找到元素'};
        try {
          var proto = el.tagName==='TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
          var setter = Object.getOwnPropertyDescriptor(proto,'value');
          if(setter && setter.set) setter.set.call(el, val); else el.value = val;
          el.dispatchEvent(new Event('input',{bubbles:true}));
          el.dispatchEvent(new Event('change',{bubbles:true}));
          return {ok:true,msg:'已填文本',tag:el.tagName.toLowerCase()};
        } catch(e){ return {ok:false,msg:'填充失败:'+e.message}; }
      })();
      ''';
    }
    return '''
    (function(){
      var sel=$sel;
      var el;
      try { el = document.querySelector(sel); } catch(e){ return {ok:false,msg:'选择器无效:'+e.message}; }
      if(!el) return {ok:false,msg:'未找到元素'};
      try { el.click(); return {ok:true,msg:'已点击',tag:el.tagName.toLowerCase()}; }
      catch(e){ return {ok:false,msg:'点击失败:'+e.message}; }
    })();
    ''';
  }

  // ---------- 录制 ----------
  void _toggleRecord() async {
    final c = _ctrl;
    if (c == null) return;
    if (!_recording) {
      await c.evaluateJavascript(source: _jsHelpers + _jsStartPicker);
      setState(() => _recording = true);
      _log('进入【框选录制】模式：点网页上的输入框/按钮即可添加步骤');
    } else {
      await c.evaluateJavascript(source: _jsStopPicker);
      setState(() {
        _recording = false;
        _picked = null;
      });
      await store.Storage.saveScript(_script);
      _log('退出录制，脚本已保存（${_script.steps.length} 步）');
    }
  }

  void _onPicked(Map<String, dynamic> info) {
    setState(() => _picked = info);
    _log('框选到：<${info['tag']}> ${info['id'] ?? ''} ${info['selector'] ?? ''}');
  }

  /// 指派角色并加入脚本
  void _assign(StepAction action, String label, String value,
      {StepKind kind = StepKind.action}) async {
    final p = _picked;
    if (p == null) return;
    // 填文本步骤留空 → 自动写入 {message}，重放时替换成站点留言/全局模板
    final effectiveValue =
        (action == StepAction.fillText && value.trim().isEmpty)
            ? '{message}'
            : value;
    final step = ScriptStep(
      action: action,
      selector: (p['selector'] as String?) ?? '',
      tag: (p['tag'] as String?) ?? '',
      label: label.trim().isEmpty ? kind.label : label.trim(),
      value: effectiveValue,
      kind: kind,
    );
    setState(() {
      _script.steps.add(step);
      _picked = null;
    });
    await store.Storage.saveScript(_script);
    _log('已添加步骤：${step.label} → ${kind.label}/${step.action.label}');
  }

  /// 把框选到的表情图片存入本站真实表情库（供站点页展示），并加一个表情点击步骤
  void _saveAsEmoji(String label) async {
    final p = _picked;
    if (p == null) return;
    final src = (p['imgSrc'] as String?) ?? '';
    final alt = (p['imgAlt'] as String?) ?? '';
    final autoLabel = (p['imgLabel'] as String?) ?? '';
    var name = label.trim().isNotEmpty ? label.trim() : autoLabel.trim();
    if (name.isEmpty || name.toLowerCase() == 'img') name = alt.trim();
    if (name.isEmpty || name.toLowerCase() == 'img') {
      name = '表情${widget.site.emojiList.length + 1}';
    }
    // 同名去重，避免抓出来全叫「img」无法区分
    if (widget.site.emojiList.any((e) => e.label == name)) {
      name = '$name${widget.site.emojiList.length + 1}';
    }
    final emoji = SignEmoji(
      label: name,
      imgUrl: src,
      selector: (p['selector'] as String?) ?? '',
      value: (p['value'] as String?) ?? '',
    );
    final site = widget.site;
    setState(() {
      site.emojiList.add(emoji);
      site.hasEmoji = true;
      // 同时作为表情步骤加入脚本（点击动作）
      _script.steps.add(ScriptStep(
        action: StepAction.click,
        selector: emoji.selector,
        tag: (p['tag'] as String?) ?? 'img',
        label: emoji.label,
        kind: StepKind.emoji,
      ));
      _picked = null;
    });
    await store.Storage.updateSite(site);
    await store.Storage.saveScript(_script);
    _log('已抓取表情「${emoji.label}」并加入脚本（共 ${site.emojiList.length} 个表情）');
  }

  void _removeStep(int index) async {
    setState(() => _script.steps.removeAt(index));
    await store.Storage.saveScript(_script);
  }

  void _moveStep(int index, int delta) async {
    final j = index + delta;
    if (j < 0 || j >= _script.steps.length) return;
    setState(() {
      final s = _script.steps.removeAt(index);
      _script.steps.insert(j, s);
    });
    await store.Storage.saveScript(_script);
  }

  void _clearScript() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('清空脚本'),
        content: const Text('确定删除本站所有录制步骤？此操作不可撤销。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('清空')),
        ],
      ),
    );
    if (ok == true) {
      setState(() => _script.steps.clear());
      await store.Storage.deleteScript(widget.site.code);
      _log('脚本已清空');
    }
  }

  /// 把脚本里的 {mood}/{message} 占位替换为本站点配置值；
  /// message 留空时回退到全局模板。仅当设置里「启用填字」打开时才替换。
  String _resolveValue(String raw) {
    if (!store.Storage.fillTextEnabled) return raw;
    var out = raw;
    if (out.contains('{mood}')) {
      out = out.replaceAll('{mood}', widget.mood.isNotEmpty ? widget.mood : '开心');
    }
    if (out.contains('{message}')) {
      var msg = widget.message.isNotEmpty
          ? widget.message
          : store.Storage.globalMessage;
      out = out.replaceAll('{message}', msg);
    }
    return out;
  }

  // ---------- 重放 ----------
  Future<void> _replay() async {
    final c = _ctrl;
    if (c == null) return;
    var emojiApplied = false;
    if (_script.steps.isEmpty) {
      _log('没有可重放的步骤，请先录制');
      return;
    }
    if (_recording) {
      await c.evaluateJavascript(source: _jsStopPicker);
      setState(() => _recording = false);
    }
    setState(() {
      _replaying = true;
      _progress = 0;
      _logs.clear();
    });
    _log('开始重放：共 ${_script.steps.length} 步（验证码/滑块需你手动处理）');
    for (var i = 0; i < _script.steps.length; i++) {
      final s = _script.steps[i];
      setState(() => _progress = (i + 1) / _script.steps.length);
      if (s.delayMs > 0) {
        await Future.delayed(Duration(milliseconds: s.delayMs));
      }
      // 表情步骤：站点页选中了真实抓取的表情时，只点它一次
      // （兼容用「点击」录制的 img 步骤：看 kind 或 tag）
      String selector = s.selector;
      final isEmojiStep = s.kind == StepKind.emoji ||
          (s.action == StepAction.click && s.tag.toLowerCase() == 'img');
      if (isEmojiStep && widget.mood.isNotEmpty) {
        final match = widget.site.emojiList
            .where((e) => e.label == widget.mood)
            .toList();
        if (match.isNotEmpty) {
          if (emojiApplied) continue;
          selector = match.first.selector;
          emojiApplied = true;
        }
      }
      // 占位替换：填文本留空按 {message} 处理（兼容旧脚本）
      final raw = (s.action == StepAction.fillText && s.value.trim().isEmpty)
          ? '{message}'
          : s.value;
      final resolved = _resolveValue(raw);
      final res = await c.evaluateJavascript(
          source: _jsApply(s.action, selector, resolved));
      Map<String, dynamic>? m;
      if (res is Map) {
        m = Map<String, dynamic>.from(res);
      } else if (res is String) {
        try {
          m = Map<String, dynamic>.from(jsonDecode(res));
        } catch (_) {}
      }
      final ok = m?['ok'] == true;
      _log('第 ${i + 1} 步 ${s.label}（${s.action.label}）：'
          '${ok ? '成功' : '失败'} ${m?['msg'] ?? ''}');
      if (!ok) {
        _log('⚠ 该步骤未成功，可能页面结构变化或尚未登录；后续步骤继续尝试。');
      }
    }
    setState(() => _replaying = false);
    _log('重放结束。请到网页确认签到结果（脚本不保证签到成功）。');
  }

  // ---------- Cookie 导出 ----------
  Future<void> _exportCookies() async {
    final c = _ctrl;
    if (c == null) return;
    final url = Uri.parse(_initialUrl);
    final cookies = await CookieManager.instance().getCookies(url: url);
    final sb = StringBuffer();
    for (final ck in cookies) {
      sb.writeln('${ck.name}=${ck.value};');
    }
    if (cookies.isEmpty) {
      _log('当前站点没有可读 Cookie（或未登录）');
      return;
    }
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Cookie（${cookies.length} 条）'),
        content: SingleChildScrollView(
          child: SelectableText(sb.toString()),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('关闭')),
        ],
      ),
    );
    _log('已导出 ${cookies.length} 条 Cookie，可长按复制');
  }

  Future<void> _reload() async => _ctrl?.reload();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text(widget.site.name),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () => Navigator.pop(context),
        ),
        actions: [
          IconButton(
            tooltip: '刷新',
            icon: const Icon(Icons.refresh),
            onPressed: _reload,
          ),
          IconButton(
            tooltip: '导出 Cookie',
            icon: const Icon(Icons.cookie_outlined),
            onPressed: _exportCookies,
          ),
        ],
      ),
      body: Column(
        children: [
          if (_replaying)
            LinearProgressIndicator(value: _progress, minHeight: 3),
          _modeBar(),
          Expanded(
            flex: 6,
            child: Stack(
              children: [
                InAppWebView(
                  initialUrlRequest: URLRequest(url: Uri.parse(_initialUrl)),
                  initialOptions: InAppWebViewGroupOptions(
                    crossPlatform: InAppWebViewOptions(
                      javaScriptEnabled: true,
                      useShouldOverrideUrlLoading: false,
                      mediaPlaybackRequiresUserGesture: false,
                    ),
                    android: AndroidInAppWebViewOptions(
                      useHybridComposition: true,
                      domStorageEnabled: true,
                    ),
                  ),
                  onWebViewCreated: (c) {
                    _ctrl = c;
                    c.addJavaScriptHandler(
                      handlerName: 'fsPicked',
                      callback: (args) {
                        if (args.isNotEmpty && args.first is Map) {
                          _onPicked(Map<String, dynamic>.from(args.first));
                        }
                      },
                    );
                  },
                  onLoadStop: (c, url) async {
                    await c.evaluateJavascript(source: _jsHelpers);
                    if (_recording) {
                      await c.evaluateJavascript(
                          source: _jsHelpers + _jsStartPicker);
                    }
                    _log('页面加载：${url?.toString() ?? ''}');
                    // 自动签到：首屏加载完成后延迟触发一次脚本重放
                    if (widget.autoReplay &&
                        !_autoReplayAttempted &&
                        _script.steps.isNotEmpty) {
                      _autoReplayAttempted = true;
                      _log('自动签到：1.2 秒后重放脚本');
                      await Future.delayed(const Duration(milliseconds: 1200));
                      if (mounted) _replay();
                    }
                  },
                  onProgressChanged: (c, progress) {
                    if (!_replaying) {
                      setState(() => _progress = progress / 100);
                    }
                  },
                ),
                if (_recording)
                  Positioned(
                    left: 12,
                    top: 12,
                    child: TweenAnimationBuilder<double>(
                      tween: Tween<double>(begin: 0, end: 1),
                      duration: const Duration(milliseconds: 280),
                      curve: Curves.easeOutCubic,
                      builder: (context, t, child) => Opacity(
                        opacity: t,
                        child: Transform.translate(
                          offset: Offset(0, -10 * (1 - t)),
                          child: child,
                        ),
                      ),
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                            horizontal: 12, vertical: 6),
                        decoration: BoxDecoration(
                          color: Colors.blue.withOpacity(0.9),
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: const Text('录制中：点网页元素框选',
                            style: TextStyle(color: Colors.white, fontSize: 12)),
                      ),
                    ),
                  ),
              ],
            ),
          ),
          AnimatedSize(
            duration: const Duration(milliseconds: 280),
            curve: Curves.easeInOutCubic,
            alignment: Alignment.topCenter,
            child: _picked != null
                ? _pickedPanel(_picked!)
                : const SizedBox(width: double.infinity),
          ),
          Expanded(
            flex: 4,
            child: _scriptPanel(),
          ),
        ],
      ),
    );
  }

  Widget _modeBar() {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      color: Theme.of(context).colorScheme.surfaceVariant.withOpacity(0.5),
      child: Row(
        children: [
          Expanded(
            child: ElevatedButton.icon(
              icon: Icon(_recording ? Icons.stop : Icons.select_all),
              label: Text(_recording ? '结束录制' : '框选录制'),
              style: ElevatedButton.styleFrom(
                primary:
                    _recording ? Colors.red.shade600 : Colors.blue.shade700,
                onPrimary: Colors.white,
              ),
              onPressed: _replaying ? null : _toggleRecord,
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: ElevatedButton.icon(
              icon: const Icon(Icons.play_arrow),
              label: Text(_replaying ? '重放中…' : '重放签到'),
              onPressed: _replaying ? null : _replay,
            ),
          ),
        ],
      ),
    );
  }

  Widget _pickedPanel(Map<String, dynamic> p) {
    final labelCtrl = TextEditingController(
        text: (p['id'] as String?)?.isNotEmpty == true
            ? p['id'] as String
            : (p['tag'] as String?) ?? '');
    final valueCtrl = TextEditingController();
    final tag = p['tag'] ?? '?';
    final id = (p['id'] as String?) ?? '';
    final name = (p['name'] as String?) ?? '';
    final selector = (p['selector'] as String?) ?? '';
    final isImg = tag == 'img' && ((p['imgSrc'] as String?) ?? '').isNotEmpty;
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      color: Colors.blue.shade50,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('已框选：<$tag> id=$id name=$name',
              style: const TextStyle(fontSize: 12, fontWeight: FontWeight.bold)),
          Text('定位：$selector',
              style: const TextStyle(fontSize: 10, color: Colors.black54),
              maxLines: 1,
              overflow: TextOverflow.ellipsis),
          const SizedBox(height: 8),
          Row(
            children: [
              SizedBox(
                width: 120,
                child: TextField(
                  controller: labelCtrl,
                  decoration: const InputDecoration(
                      isDense: true, labelText: '步骤名称'),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: TextField(
                  controller: valueCtrl,
                  decoration: const InputDecoration(
                      isDense: true, labelText: '填入文本（点击动作可留空）'),
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Wrap(spacing: 8, runSpacing: 6, children: [
            ElevatedButton.icon(
              icon: const Icon(Icons.text_fields, size: 16),
              label: const Text('填文本'),
              onPressed: () => _assign(StepAction.fillText, labelCtrl.text,
                  valueCtrl.text,
                  kind: StepKind.textField),
            ),
            ElevatedButton.icon(
              icon: const Icon(Icons.touch_app, size: 16),
              label: const Text('点击'),
              style: ElevatedButton.styleFrom(
                  primary: Colors.green.shade700, onPrimary: Colors.white),
              onPressed: () => _assign(StepAction.click, labelCtrl.text,
                  valueCtrl.text,
                  kind: StepKind.action),
            ),
            OutlinedButton.icon(
              icon: const Icon(Icons.how_to_reg, size: 16),
              label: const Text('签到按钮'),
              onPressed: () => _assign(StepAction.click, labelCtrl.text,
                  valueCtrl.text,
                  kind: StepKind.signButton),
            ),
            if (isImg)
              ElevatedButton.icon(
                icon: const Icon(Icons.emoji_emotions, size: 16),
                label: const Text('抓为表情'),
                style: ElevatedButton.styleFrom(
                    primary: Colors.orange.shade700, onPrimary: Colors.white),
                onPressed: () => _saveAsEmoji(
                    labelCtrl.text.isNotEmpty
                        ? labelCtrl.text
                        : ((p['imgAlt'] as String?) ?? '')),
              ),
            TextButton(
              onPressed: () => setState(() => _picked = null),
              child: const Text('忽略'),
            ),
          ]),
        ],
      ),
    );
  }

  Widget _scriptPanel() {
    return DefaultTabController(
      length: 2,
      child: Column(
        children: [
          TabBar(
            tabs: [
              Tab(text: '脚本步骤 (${_script.steps.length})'),
              const Tab(text: '执行日志'),
            ],
          ),
          Expanded(
            child: TabBarView(
              children: [
                _stepsView(),
                _logsView(),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _stepsView() {
    if (_script.steps.isEmpty) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            '还没有脚本。点「框选录制」，在网页上点输入框和按钮，\n'
            '给它们指派「填文本 / 点击」，即可生成可重放的签到脚本。\n\n'
            '验证码、滑块、广告需你手动处理，本工具不绕过。',
            textAlign: TextAlign.center,
            style: const TextStyle(fontSize: 13, color: Colors.grey),
          ),
        ),
      );
    }
    return Column(
      children: [
        Expanded(
          child: ListView.builder(
            itemCount: _script.steps.length,
            itemBuilder: (c, i) {
              final s = _script.steps[i];
              return ListTile(
                dense: true,
                leading: CircleAvatar(
                  radius: 14,
                  backgroundColor: s.action == StepAction.fillText
                      ? Colors.blue.shade100
                      : Colors.green.shade100,
                  child: Text('${i + 1}', style: const TextStyle(fontSize: 11)),
                ),
                title: Text('${s.label} · ${s.action.label}'
                    '${s.action == StepAction.fillText && s.value.isNotEmpty ? '「${s.value}」' : ''}'),
                subtitle: Text(s.selector,
                    style: const TextStyle(fontSize: 10),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(
                      icon: const Icon(Icons.arrow_upward, size: 16),
                      onPressed: i == 0 ? null : () => _moveStep(i, -1),
                    ),
                    IconButton(
                      icon: const Icon(Icons.arrow_downward, size: 16),
                      onPressed: i == _script.steps.length - 1
                          ? null
                          : () => _moveStep(i, 1),
                    ),
                    IconButton(
                      icon: const Icon(Icons.delete_outline, size: 16),
                      onPressed: () => _removeStep(i),
                    ),
                  ],
                ),
              );
            },
          ),
        ),
        TextButton.icon(
          icon: const Icon(Icons.delete_sweep, size: 16),
          label: const Text('清空脚本'),
          onPressed: _clearScript,
        ),
      ],
    );
  }

  Widget _logsView() {
    return ListView.builder(
      itemCount: _logs.length,
      reverse: true,
      itemBuilder: (c, i) => Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 2),
        child: Text(_logs[_logs.length - 1 - i],
            style: const TextStyle(fontSize: 11, fontFamily: 'monospace')),
      ),
    );
  }
}
