/// Cookie 导出（实验性）
/// 只导出 WebView 当前已持有、且与该站点域名匹配的 Cookie。
/// 不猜测、不伪造、不复用旧版明文 Cookie；文件写到应用文档目录的 cookies/ 下。
import 'dart:io';
import 'package:flutter_inappwebview/flutter_inappwebview.dart';
import 'package:path_provider/path_provider.dart';
import 'models.dart';

class CookieService {
  /// 取某站点 url + signinUrl 两个域名下的 Cookie，整理成 Netscape 风格文本
  static Future<String> collectForSite(Site site) async {
    final cm = CookieManager.instance();
    final hosts = <Uri>[];
    for ( final s in <String>[site.url, site.signInUrl]) {
      if (s.isEmpty) continue;
      final u = Uri.tryParse(s);
      if (u != null && !hosts.any((e) => e.host == u.host)) hosts.add(u);
    }
    final sb = StringBuffer();
    sb.writeln('# ${site.name} (${site.code})');
    sb.writeln('# 导出时间：${DateTime.now().toLocal()}');
    sb.writeln('# 实验性功能：仅含本 App WebView 当前持有的该域名 Cookie');
    int count = 0;
    for (final u in hosts) {
      final cookies = await cm.getCookies(url: u);
      for (final ck in cookies) {
        sb.writeln('${u.host}\tTRUE\t/\tFALSE\t0\t${ck.name}\t${ck.value}');
        count++;
      }
    }
    sb.writeln('# 共 $count 条');
    return sb.toString();
  }

  /// 导出多个站点；每个站点单独一个 txt 文件，返回写出的文件路径列表
  static Future<List<String>> export(
    List<Site> sites, {
    required bool all,
    List<String>? selectedCodes,
  }) async {
    final targets = all
        ? sites
        : sites.where((s) => selectedCodes?.contains(s.code) == true).toList();
    if (targets.isEmpty) return <String>[];

    final dir = await _outDir();
    final paths = <String>[];
    for (final site in targets) {
      final text = await collectForSite(site);
      final safe = site.name.replaceAll(RegExp(r'[\\/:*?"<>|\s]'), '_');
      final file = File('${dir.path}/${site.code}_$safe.txt');
      await file.writeAsString(text);
      paths.add(file.path);
    }
    return paths;
  }

  static Future<Directory> _outDir() async {
    Directory base;
    try {
      base = await getExternalStorageDirectory() ??
          await getApplicationDocumentsDirectory();
    } catch (_) {
      base = await getApplicationDocumentsDirectory();
    }
    final dir = Directory('${base.path}/cookies');
    if (!await dir.exists()) await dir.create(recursive: true);
    return dir;
  }

  static Future<String> outputDirPath() async => (await _outDir()).path;

  /// 把用户粘贴的 Cookie 字符串（name=value; name2=value2; ...）注入到站点域名。
  /// 只使用用户显式提供的字符串，不做任何猜测/伪造。返回成功注入的条数。
  /// 支持浏览器复制来的整行（含 "Cookie: " 前缀）与换行分隔。
  static Future<int> importCookieString(Site site, String raw) async {
    final cm = CookieManager.instance();
    final uri = Uri.tryParse(site.signInUrl.isNotEmpty ? site.signInUrl : site.url);
    if (uri == null) return 0;
    var text = raw.trim();
    if (text.isEmpty) return 0;
    // 去掉可能的 "Cookie:" 前缀
    if (text.toLowerCase().startsWith('cookie:')) {
      text = text.substring(7);
    }
    // 按分号或换行拆分，支持 "name=value" 或 "name=value;"
    final parts = text.split(RegExp(r'[;\n\r]'));
    int count = 0;
    for (final part in parts) {
      final seg = part.trim();
      if (seg.isEmpty || !seg.contains('=')) continue;
      final idx = seg.indexOf('=');
      final name = seg.substring(0, idx).trim();
      final value = seg.substring(idx + 1).trim();
      if (name.isEmpty || value.isEmpty) continue;
      try {
        await cm.setCookie(url: uri, name: name, value: value);
        count++;
      } catch (_) {
        // 单条失败不影响其它条
      }
    }
    return count;
  }
}
