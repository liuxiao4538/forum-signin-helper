/// 持久化层：SharedPreferences 存站点列表、脚本、设置。
/// 13 站为"可编辑样例"，取自旧版配置，便于接手；不预置任何签到 DOM 规则。
import 'dart:convert';
import 'package:shared_preferences/shared_preferences.dart';
import 'models.dart';

class Storage {
  static const _kSites = 'sites_v1';
  static const _kScriptPrefix = 'script_v1_';
  static const _kDark = 'dark_mode';
  static const _kFillText = 'enable_fill_text';
  static const _kGlobalMessage = 'global_message';
  static SharedPreferences? _prefs;

  static Future<void> init() async =>
      _prefs = await SharedPreferences.getInstance();

  static SharedPreferences get p {
    final prefs = _prefs;
    if (prefs == null) throw StateError('Storage.init() 尚未调用');
    return prefs;
  }

  // ---------- 13 站样例 ----------
  static List<Site> presetSites() {
    final raw = <List<String>>[
      ['S1', '天使动漫', 'https://www.tsdm39.com/', 'https://www.tsdm39.com/plugin.php?id=dsu_paulsign:sign'],
      ['S2', 'ZMX 论坛', 'https://bbs.itzmx.com/', 'https://bbs.itzmx.com/dsu_paulsign-sign.html'],
      ['S3', '远景论坛', 'https://bbs.pcbeta.com/', 'https://bbs.pcbeta.com/'],
      ['S4', '南+论坛', 'https://bbs.south-plus.org/', 'https://bbs.south-plus.org/plugin.php?H_name-tasks.html'],
      ['S5', '老王论坛', 'https://laowang.vip/', 'https://laowang.vip/plugin.php?id=k_misign:sign&mobile=2'],
      ['S6', '99Gal', 'https://bbs.99gal.com/', 'https://bbs.99gal.com/kf_growup.php'],
      ['S7', 'ZodGame', 'https://zodgame.xyz/', 'https://zodgame.xyz/plugin.php?id=dsu_paulsign:sign&mobile=yes'],
      ['S8', '72 仓库', 'http://72.46.129.154/', 'http://72.46.129.154/index.php?skinco=wind'],
      ['S9', '星空天空', 'https://www.skyey2.com/', 'https://www.skyey2.com/'],
      ['S10', 'Seikuu', 'https://bbs2.seikuu.com/', 'https://bbs2.seikuu.com/plugin.php?id=dsu_paulsign:sign'],
      ['S11', '真白萌', 'https://masiro.me/', 'https://masiro.me/'],
      ['S12', '终音社', 'https://www.mikuclub.win/', 'https://www.mikuclub.win/char'],
      ['S13', '维咔', 'https://www.vikacg.com/', 'https://www.vikacg.com/wallet/mission'],
    ];
    return List.generate(raw.length, (i) {
      final r = raw[i];
      return Site(code: r[0], name: r[1], url: r[2], signInUrl: r[3], order: i);
    });
  }

  static List<Site> loadSites() {
    final s = p.getString(_kSites);
    if (s == null || s.isEmpty) return presetSites();
    try {
      final list = jsonDecode(s) as List;
      if (list.isEmpty) return presetSites();
      return list
          .map((e) => Site.fromJson(Map<String, dynamic>.from(e)))
          .toList()
        ..sort((a, b) => a.order.compareTo(b.order));
    } catch (_) {
      return presetSites();
    }
  }

  static Future<void> saveSites(List<Site> sites) =>
      p.setString(_kSites, jsonEncode(sites.map((s) => s.toJson()).toList()));

  /// 按 code 更新单个站点，避免用单元素列表覆盖整个站点表。
  static Future<void> updateSite(Site site) async {
    final sites = loadSites();
    final idx = sites.indexWhere((s) => s.code == site.code);
    if (idx >= 0) {
      sites[idx] = site;
    } else {
      sites.add(site);
    }
    await saveSites(sites);
  }

  // ---------- 脚本 ----------
  static SignScript loadScript(String siteCode) {
    final s = p.getString(_kScriptPrefix + siteCode);
    if (s == null || s.isEmpty) return SignScript(siteCode: siteCode);
    try {
      return SignScript.fromJson(Map<String, dynamic>.from(jsonDecode(s)));
    } catch (_) {
      return SignScript(siteCode: siteCode);
    }
  }

  static Future<void> saveScript(SignScript script) =>
      p.setString(_kScriptPrefix + script.siteCode, jsonEncode(script.toJson()));

  static Future<void> deleteScript(String siteCode) =>
      p.remove(_kScriptPrefix + siteCode);

  static bool hasScript(String siteCode) =>
      (p.getString(_kScriptPrefix + siteCode) ?? '').isNotEmpty;

  // ---------- 设置 ----------
  static bool get darkMode => p.getBool(_kDark) ?? false;
  static Future<void> setDarkMode(bool v) => p.setBool(_kDark, v);

  static bool get fillTextEnabled => p.getBool(_kFillText) ?? false;
  static Future<void> setFillTextEnabled(bool v) => p.setBool(_kFillText, v);

  static String get globalMessage => p.getString(_kGlobalMessage) ?? '';
  static Future<void> setGlobalMessage(String v) =>
      p.setString(_kGlobalMessage, v);
}
