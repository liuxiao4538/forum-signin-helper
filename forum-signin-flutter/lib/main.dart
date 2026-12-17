import 'package:flutter/material.dart';
import 'cookie_service.dart';
import 'models.dart';
import 'silent_sign.dart';
import 'storage.dart' as store;
import 'webview_page.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await store.Storage.init();
  runApp(const ForumSignInApp());
}

class ForumSignInApp extends StatefulWidget {
  const ForumSignInApp({Key? key}) : super(key: key);
  @override
  State<ForumSignInApp> createState() => _ForumSignInAppState();
}

class _ForumSignInAppState extends State<ForumSignInApp> {
  bool _dark = store.Storage.darkMode;
  void _toggleDark(bool v) {
    setState(() => _dark = v);
    store.Storage.setDarkMode(v);
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: '论坛签到助手',
      theme: ThemeData(
          useMaterial3: true, colorSchemeSeed: Colors.indigo,
          brightness: Brightness.light),
      darkTheme: ThemeData(
          useMaterial3: true, colorSchemeSeed: Colors.indigo,
          brightness: Brightness.dark),
      themeMode: _dark ? ThemeMode.dark : ThemeMode.light,
      home: AppShell(dark: _dark, onToggleDark: _toggleDark),
    );
  }
}

/// 三栏骨架：首页 / 站点 / 设置（后续可加第四栏）
class AppShell extends StatefulWidget {
  final bool dark;
  final ValueChanged<bool> onToggleDark;
  const AppShell({Key? key, required this.dark, required this.onToggleDark})
      : super(key: key);
  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  int _tab = 0;
  List<Site> _sites = <Site>[];
  final Set<String> _expanded = <String>{};
  bool _silentBusy = false; // 静默签到进行中
  // 三栏滑动切换控制器（带过渡动画，避免瞬切生硬）
  final PageController _pageCtrl = PageController(initialPage: 0);

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _pageCtrl.dispose();
    super.dispose();
  }

  void _load() => setState(() => _sites = store.Storage.loadSites());
  Future<void> _persist() => store.Storage.saveSites(_sites);

  List<Site> get _sorted {
    final l = List<Site>.from(_sites)..sort((a, b) => a.order.compareTo(b.order));
    return l;
  }

  List<Site> get _visible => _sorted.where((s) => s.enabled).toList();

  void _openWeb(Site site, {bool atSignIn = false, bool autoReplay = false}) {
    Navigator.push(
      context,
      MaterialPageRoute(
        builder: (_) => WebViewPage(
          site: site,
          startAtSignIn: atSignIn,
          autoReplay: autoReplay,
          mood: site.mood,
          message: site.message,
        ),
      ),
    ).then((_) => _load()); // 返回后重新载入，确保录到的表情/脚本改动即时显示
  }

  /// 静默签到：后台无界面 WebView 执行脚本，全程不弹网页
  Future<void> _silentSign(Site site) async {
    if (_silentBusy) return;
    setState(() => _silentBusy = true);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text('正在后台签到 ${site.name}…（不弹网页）')),
    );
    try {
      final result = await SilentSignService.run(site);
      if (!mounted) return;
      if (!result.ran) {
        _showSilentResult(site.name, '未执行：${result.reason}', <String>[]);
        return;
      }
      final lines = result.steps
          .map((s) => '${s.ok ? '✓' : '✗'} ${s.label}：${s.msg}')
          .toList();
      final head = result.allOk
          ? '脚本步骤全部执行成功'
          : '执行 ${result.okCount}/${result.steps.length} 步成功（需人工的环节请自行处理）';
      _showSilentResult(site.name, head, lines);
    } catch (e) {
      if (!mounted) return;
      _showSilentResult(site.name, '出错：$e', <String>[]);
    } finally {
      if (mounted) setState(() => _silentBusy = false);
    }
  }

  void _showSilentResult(String name, String head, List<String> lines) {
    showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('$name · 静默签到结果'),
        content: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(head, style: const TextStyle(fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              ...lines.map((l) => Padding(
                    padding: const EdgeInsets.symmetric(vertical: 2),
                    child: Text(l, style: const TextStyle(fontSize: 12)),
                  )),
              const SizedBox(height: 8),
              const Text('脚本执行 ≠ 签到成功，请到网站确认实际结果。验证码/滑块未处理。',
                  style: TextStyle(fontSize: 11, color: Colors.grey)),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c), child: const Text('关闭')),
        ],
      ),
    );
  }

  /// Cookie 粘贴导入：解析用户字符串并注入 WebView，保存以便静默签到复用
  Future<void> _importCookie(Site site) async {
    final ctrl = TextEditingController(text: site.cookie);
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('${site.name} · Cookie 登录'),
        content: SingleChildScrollView(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Text(
              '从浏览器登录后复制该站 Cookie（形如 name=value; name2=value2），粘贴到下方。'
              '仅保存到本 App，用于该站后台签到。不破解、不伪造。',
              style: TextStyle(fontSize: 12),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: ctrl,
              maxLines: 5,
              decoration: const InputDecoration(
                isDense: true,
                hintText: 'Cookie: xxxxx=yyy; zzz=...',
                border: OutlineInputBorder(),
              ),
            ),
          ]),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('保存并注入')),
        ],
      ),
    );
    if (ok != true) return;
    final raw = ctrl.text.trim();
    await _updateSite(site, (s) => s.cookie = raw);
    if (raw.isEmpty) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('已清空该站 Cookie')));
      return;
    }
    final count = await CookieService.importCookieString(site, raw);
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text('已注入 $count 条 Cookie 到 ${site.name}（域名匹配部分）')),
    );
  }

  Future<void> _addSite() async {
    final site = await showDialog<Site>(
        context: context, builder: (_) => const SiteEditDialog());
    if (site != null) {
      setState(() => _sites.add(site));
      await _persist();
    }
  }

  Future<void> _editSite(Site site) async {
    final edited = await showDialog<Site>(
        context: context, builder: (_) => SiteEditDialog(site: site));
    if (edited != null) {
      setState(() {
        final i = _sites.indexWhere((s) => s.code == site.code);
        if (i >= 0) _sites[i] = edited;
      });
      await _persist();
    }
  }

  Future<void> _deleteSite(Site site) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('删除 ${site.name}？'),
        content: const Text('仅从列表移除，脚本仍保留但不可见。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('删除')),
        ],
      ),
    );
    if (ok == true) {
      setState(() => _sites.removeWhere((s) => s.code == site.code));
      await _persist();
    }
  }

  Future<void> _updateSite(Site site, void Function(Site) fn) async {
    setState(() => fn(site));
    await _persist();
  }

  @override
  Widget build(BuildContext context) {
    final titles = <String>['首页', '站点', '设置'];
    return Scaffold(
      appBar: AppBar(
        title: Text(titles[_tab]),
        actions: [
          IconButton(
            tooltip: widget.dark ? '切亮色' : '切暗色',
            icon: Icon(widget.dark ? Icons.light_mode : Icons.dark_mode),
            onPressed: () => widget.onToggleDark(!widget.dark),
          ),
          IconButton(
            tooltip: '关于',
            icon: const Icon(Icons.info_outline),
            onPressed: _about,
          ),
        ],
      ),
      floatingActionButton: _tab == 0
          ? FloatingActionButton(onPressed: _addSite, child: const Icon(Icons.add))
          : null,
      bottomNavigationBar: BottomNavigationBar(
        currentIndex: _tab,
        onTap: (i) {
          // 先切状态让底部高亮立即响应，再平滑滑动到目标页
          setState(() => _tab = i);
          _pageCtrl.animateToPage(
            i,
            duration: const Duration(milliseconds: 320),
            curve: Curves.easeInOutCubic,
          );
        },
        type: BottomNavigationBarType.fixed,
        selectedItemColor: Theme.of(context).colorScheme.primary,
        items: const [
          BottomNavigationBarItem(icon: Icon(Icons.home_outlined), label: '首页'),
          BottomNavigationBarItem(icon: Icon(Icons.list_alt), label: '站点'),
          BottomNavigationBarItem(icon: Icon(Icons.settings_outlined), label: '设置'),
        ],
      ),
      // PageView：三栏左右滑动切换；onPageChanged 让手势滑动与底部栏同步
      body: PageView(
        controller: _pageCtrl,
        onPageChanged: (i) {
          if (_tab != i) setState(() => _tab = i);
        },
        children: [
          _homeTab(),
          _sitesTab(),
          _settingsTab(),
        ],
      ),
    );
  }

  // ==================== 首页 ====================
  Widget _homeTab() {
    final cs = Theme.of(context).colorScheme;
    final hasScript = _sites.where((s) => store.Storage.hasScript(s.code)).length;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Text('一个 App 管理多个论坛 · 框选网页元素生成签到脚本',
            style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(child: _statCard(Icons.dns_outlined, '站点', '${_sites.length}')),
            const SizedBox(width: 10),
            Expanded(child: _statCard(Icons.description_outlined, '脚本', '$hasScript')),
            const SizedBox(width: 10),
            Expanded(child: _statCard(Icons.visibility_outlined, '启用', '${_visible.length}')),
          ],
        ),
        const SizedBox(height: 16),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text('站点列表', style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold, color: cs.onSurface)),
            TextButton.icon(
              icon: const Icon(Icons.restore, size: 15),
              label: const Text('恢复样例'),
              onPressed: _resetSites,
            ),
          ],
        ),
        const SizedBox(height: 4),
        if (_sorted.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 40),
            child: Center(child: Text('没有站点，点右下角 + 添加')),
          ),
        ..._sorted.map((s) => _homeCard(s)),
      ],
    );
  }

  Widget _statCard(IconData icon, String label, String value) {
    final cs = Theme.of(context).colorScheme;
    return Card(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 16, horizontal: 8),
        child: Column(
          children: [
            Icon(icon, color: cs.primary, size: 22),
            const SizedBox(height: 6),
            Text(value, style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold, color: cs.onSurface)),
            Text(label, style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
          ],
        ),
      ),
    );
  }

  Widget _homeCard(Site site) {
    final cs = Theme.of(context).colorScheme;
    final hasScript = store.Storage.hasScript(site.code);
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            CircleAvatar(
              backgroundColor: cs.primaryContainer,
              child: Text(site.name.isNotEmpty ? site.name[0] : '?',
                  style: TextStyle(color: cs.onPrimaryContainer)),
            ),
            const SizedBox(width: 12),
            Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(site.name, style: const TextStyle(fontSize: 15, fontWeight: FontWeight.bold)),
              Text(site.url, style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant),
                  maxLines: 1, overflow: TextOverflow.ellipsis),
            ])),
            if (!site.enabled)
              Chip(label: const Text('已隐藏'), visualDensity: VisualDensity.compact),
            if (hasScript)
              Chip(label: const Text('有脚本'), visualDensity: VisualDensity.compact,
                  avatar: Icon(Icons.check_circle, size: 13, color: cs.primary)),
          ]),
          const SizedBox(height: 10),
          Row(children: [
            Expanded(child: ElevatedButton.icon(
              icon: const Icon(Icons.play_arrow, size: 16),
              label: const Text('打开 / 签到'),
              onPressed: site.enabled ? () => _openWeb(site) : null,
            )),
            const SizedBox(width: 8),
            Expanded(child: OutlinedButton.icon(
              icon: const Icon(Icons.login, size: 16),
              label: const Text('签到页'),
              onPressed: site.enabled ? () => _openWeb(site, atSignIn: true) : null,
            )),
          ]),
          Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
            Text('编号 ${site.code}', style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
            Row(children: [
              IconButton(tooltip: '编辑', icon: const Icon(Icons.edit_outlined, size: 18),
                  onPressed: () => _editSite(site)),
              IconButton(tooltip: '删除', icon: const Icon(Icons.delete_outline, size: 18),
                  onPressed: () => _deleteSite(site)),
            ]),
          ]),
        ]),
      ),
    );
  }

  // ==================== 站点（管理，参考图2） ====================
  Widget _sitesTab() {
    final cs = Theme.of(context).colorScheme;
    final adapted = _visible.where((s) => store.Storage.hasScript(s.code)).length;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Text('共 ${_visible.length} 站 · $adapted 站已录制脚本 · 点站点名可改名',
            style: TextStyle(fontSize: 13, color: cs.onSurfaceVariant)),
        const SizedBox(height: 12),
        if (_visible.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 40),
            child: Center(child: Text('没有启用的站点，去设置里显示或在首页添加')),
          ),
        ..._visible.map((s) => _manageCard(s)),
      ],
    );
  }

  Widget _manageCard(Site site) {
    final cs = Theme.of(context).colorScheme;
    final expanded = _expanded.contains(site.code);
    final hasScript = store.Storage.hasScript(site.code);
    final fillOn = store.Storage.fillTextEnabled;
    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            CircleAvatar(
              backgroundColor: cs.primaryContainer,
              child: Text(site.name.isNotEmpty ? site.name[0] : '?',
                  style: TextStyle(color: cs.onPrimaryContainer)),
            ),
            const SizedBox(width: 12),
            Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              InkWell(
                onTap: () => _editSite(site),
                child: Row(children: [
                  Flexible(child: Text(site.name, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
                      overflow: TextOverflow.ellipsis)),
                  Icon(Icons.edit_outlined, size: 13, color: cs.onSurfaceVariant),
                ]),
              ),
              const SizedBox(height: 2),
              Text(site.hasScriptLabel(hasScript), style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
            ])),
            IconButton(
              tooltip: expanded ? '收起' : '展开',
              icon: AnimatedRotation(
                turns: expanded ? 0.5 : 0.0,
                duration: const Duration(milliseconds: 280),
                curve: Curves.easeInOutCubic,
                child: const Icon(Icons.expand_more),
              ),
              onPressed: () => setState(() {
                expanded ? _expanded.remove(site.code) : _expanded.add(site.code);
              }),
            ),
          ]),
          const SizedBox(height: 8),
          Wrap(spacing: 8, runSpacing: 6, children: [
            Chip(label: Text(hasScript ? '有脚本' : '未录制'), visualDensity: VisualDensity.compact),
            if (site.hasEmoji)
              Chip(label: Text('${moodEmoji(site.mood)} ${site.mood}'), visualDensity: VisualDensity.compact),
            if (site.hasText)
              const Chip(label: Text('文字'), visualDensity: VisualDensity.compact),
          ]),
          AnimatedSize(
            duration: const Duration(milliseconds: 300),
            curve: Curves.easeInOutCubic,
            alignment: Alignment.topCenter,
            child: ClipRect(
              child: expanded
                  ? Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const SizedBox(height: 10),
                        if (site.hasEmoji) ...[
              Text('自动签到内容', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: cs.onSurface)),
              const SizedBox(height: 6),
              InputDecorator(
                decoration: InputDecoration(
                  isDense: true,
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
                  labelText: '签到心情',
                ),
                child: DropdownButtonHideUnderline(
                  child: DropdownButton<String>(
                    value: kMoodOptions.contains(site.mood) ? site.mood : '开心',
                    isDense: true,
                    isExpanded: true,
                    onChanged: (v) {
                      if (v != null) _updateSite(site, (s) => s.mood = v);
                    },
                    items: kMoodOptions.map((m) => DropdownMenuItem<String>(
                      value: m, child: Text('${moodEmoji(m)}  $m'),
                    )).toList(),
                  ),
                ),
              ),
              const SizedBox(height: 8),
            ],
            if (site.hasText) ...[
              TextField(
                controller: TextEditingController(text: site.message),
                decoration: InputDecoration(
                  isDense: true,
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
                  hintText: '今天想说的话（留空用全局模板）',
                ),
                maxLines: 2,
                onChanged: (v) {
                  site.message = v;
                  store.Storage.saveSites(_sites);
                },
              ),
              const SizedBox(height: 8),
            ],
            if (fillOn && (site.hasEmoji || site.hasText))
              Padding(
                padding: const EdgeInsets.only(bottom: 4),
                child: Text('填字已启用：{mood}/{message} 会替换为上面的值；留空的填字步骤自动用全局模板',
                    style: TextStyle(fontSize: 11, color: cs.primary)),
              ),
            // 真实抓取的表情库（来自网站，非内置硬编码）
            if (site.emojiList.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text('站点表情（真实抓取 ${site.emojiList.length} 个）',
                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: cs.onSurface)),
              const SizedBox(height: 6),
              Wrap(spacing: 8, runSpacing: 8, children: [
                ...site.emojiList.map((e) {
                  final selected = site.mood == e.label;
                  return InkWell(
                    onTap: () => _updateSite(site, (s) => s.mood = e.label),
                    borderRadius: BorderRadius.circular(10),
                    child: Container(
                      width: 62,
                      padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 2),
                      decoration: BoxDecoration(
                        color: selected ? cs.primaryContainer : cs.surfaceVariant,
                        borderRadius: BorderRadius.circular(10),
                        border: Border.all(
                          color: selected ? cs.primary : Colors.transparent, width: 2),
                      ),
                      child: Column(mainAxisSize: MainAxisSize.min, children: [
                        SizedBox(
                          width: 36,
                          height: 36,
                          child: e.imgUrl.isNotEmpty
                              ? Image.network(
                                  e.imgUrl,
                                  fit: BoxFit.contain,
                                  errorBuilder: (_, __, ___) =>
                                      Icon(Icons.emoji_emotions, color: cs.onSurfaceVariant),
                                )
                              : Icon(Icons.emoji_emotions, color: cs.onSurfaceVariant),
                        ),
                        const SizedBox(height: 2),
                        Text(e.label, style: TextStyle(fontSize: 10, color: cs.onSurfaceVariant),
                            maxLines: 1, overflow: TextOverflow.ellipsis),
                      ]),
                    ),
                  );
                }),
              ]),
              const SizedBox(height: 4),
              Text('在网页上「框选录制」时点表情图片 →「抓为表情」可继续添加',
                  style: TextStyle(fontSize: 10, color: cs.onSurfaceVariant)),
            ],
            Row(children: [
              Expanded(child: ElevatedButton.icon(
                icon: Icon(_silentBusy ? Icons.hourglass_top : Icons.bolt, size: 16),
                label: Text(_silentBusy ? '后台签到中…' : '自动签到(静默)'),
                onPressed: (site.enabled && !_silentBusy) ? () => _silentSign(site) : null,
              )),
              const SizedBox(width: 10),
              Expanded(child: OutlinedButton.icon(
                icon: const Icon(Icons.touch_app, size: 16),
                label: const Text('手动签到'),
                onPressed: site.enabled ? () => _openWeb(site, atSignIn: true) : null,
              )),
            ]),
            const SizedBox(height: 8),
            Text('更多操作', style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
            const SizedBox(height: 4),
            Wrap(spacing: 8, runSpacing: 6, children: [
              OutlinedButton.icon(
                icon: Icon(site.cookie.isNotEmpty ? Icons.cookie : Icons.cookie_outlined, size: 15),
                label: Text(site.cookie.isNotEmpty ? 'Cookie 已导入' : 'Cookie 登录'),
                onPressed: () => _importCookie(site),
              ),
              OutlinedButton(onPressed: () => _openWeb(site), child: const Text('打开首页')),
              OutlinedButton(onPressed: () => _openWeb(site, atSignIn: true), child: const Text('查看签到页')),
              OutlinedButton(
                onPressed: () async {
                  await store.Storage.deleteScript(site.code);
                  _load();
                },
                child: const Text('删除脚本'),
              ),
            ]),
                      ],
                    )
                  : const SizedBox.shrink(),
            ),
          ),
        ]),
      ),
    );
  }

  // ==================== 设置 ====================
  Widget _settingsTab() {
    final cs = Theme.of(context).colorScheme;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: Column(children: [
            _settingSwitch(
              icon: Icons.light_mode_outlined,
              title: '深色模式',
              subtitle: '切换亮 / 暗主题',
              value: widget.dark,
              onChanged: widget.onToggleDark,
            ),
            const Divider(height: 1),
            _settingSwitch(
              icon: Icons.text_fields,
              title: '启用填字',
              subtitle: '重放时用心情/留言替换脚本里的 {mood}/{message}',
              value: store.Storage.fillTextEnabled,
              onChanged: (v) async {
                await store.Storage.setFillTextEnabled(v);
                setState(() {});
              },
            ),
          ]),
        ),
        const SizedBox(height: 12),
        _sectionTitle('全局留言模板'),
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: TextField(
              controller: TextEditingController(text: store.Storage.globalMessage),
              decoration: const InputDecoration(
                isDense: true,
                hintText: '站点留言留空时用这里的内容（不填则不注入文字）',
                border: OutlineInputBorder(),
              ),
              maxLines: 2,
              onChanged: (v) => store.Storage.setGlobalMessage(v),
            ),
          ),
        ),
        const SizedBox(height: 12),
        _sectionTitle('显示 / 隐藏站点'),
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: Column(
            children: _sorted.map((s) => SwitchListTile(
              title: Text(s.name),
              subtitle: Text(s.code, style: const TextStyle(fontSize: 11)),
              value: s.enabled,
              onChanged: (v) => _updateSite(s, (site) => site.enabled = v),
            )).toList(),
          ),
        ),
        const SizedBox(height: 12),
        _sectionTitle('站点选项：表情 / 文本框'),
        Text('只对有的站点开启，没有的站点关掉后站点页不显示该项。',
            style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
        const SizedBox(height: 6),
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: Column(
            children: _sorted.map((s) => Column(children: [
              ListTile(
                dense: true,
                title: Text('${s.name}  (${s.code})'),
                subtitle: Wrap(spacing: 8, children: [
                  FilterChip(
                    label: const Text('表情'),
                    selected: s.hasEmoji,
                    onSelected: (v) => _updateSite(s, (site) => site.hasEmoji = v),
                  ),
                  FilterChip(
                    label: const Text('文本框'),
                    selected: s.hasText,
                    onSelected: (v) => _updateSite(s, (site) => site.hasText = v),
                  ),
                ]),
              ),
              const Divider(height: 1),
            ])).toList(),
          ),
        ),
        const SizedBox(height: 12),
        _sectionTitle('Cookie 导出（实验性）'),
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('只导出本 App WebView 当前持有、与站点域名匹配的 Cookie，写到应用文档目录 cookies/。',
                  style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
              const SizedBox(height: 10),
              Row(children: [
                Expanded(child: OutlinedButton.icon(
                  icon: const Icon(Icons.file_download_outlined, size: 16),
                  label: const Text('导出全部'),
                  onPressed: () => _doExport(null),
                )),
                const SizedBox(width: 8),
                Expanded(child: OutlinedButton.icon(
                  icon: const Icon(Icons.file_download, size: 16),
                  label: const Text('选择站点'),
                  onPressed: _pickAndExport,
                )),
              ]),
            ]),
          ),
        ),
        const SizedBox(height: 12),
        _sectionTitle('关于'),
        Card(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
          child: ListTile(
            title: const Text('论坛签到助手 · Flutter 版 v2.9'),
            subtitle: const Text('框选录制签到脚本 · 不绕过验证码/滑块 · 不刷分'),
            onTap: _about,
          ),
        ),
      ],
    );
  }

  Widget _settingSwitch({
    required IconData icon,
    required String title,
    required String subtitle,
    required bool value,
    required ValueChanged<bool> onChanged,
  }) {
    return SwitchListTile(
      secondary: Icon(icon),
      title: Text(title),
      subtitle: Text(subtitle, style: const TextStyle(fontSize: 11)),
      value: value,
      onChanged: onChanged,
    );
  }

  Widget _sectionTitle(String t) => Padding(
        padding: const EdgeInsets.only(left: 2, bottom: 6),
        child: Text(t, style: TextStyle(fontSize: 14, fontWeight: FontWeight.bold,
            color: Theme.of(context).colorScheme.onSurface)),
      );

  Future<void> _doExport(List<Site>? sites) async {
    try {
      final paths = sites == null
          ? await CookieService.export(_sites, all: true)
          : await CookieService.export(_sites, all: false,
              selectedCodes: sites.map((s) => s.code).toList());
      final dir = await CookieService.outputDirPath();
      if (!mounted) return;
      showDialog(
        context: context,
        builder: (c) => AlertDialog(
          title: const Text('Cookie 导出完成'),
          content: SingleChildScrollView(child: Text(
            '写出 ${paths.length} 个文件：\n${paths.map((p) => p.split('/').last).join('\n')}\n\n目录：$dir\n\n'
            '提示：Cookie 含登录凭证，请妥善保管，用后删除。',
          )),
          actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('关闭'))],
        ),
      );
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('导出失败：$e')));
    }
  }

  Future<void> _pickAndExport() async {
    final selected = <String>{};
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => StatefulBuilder(builder: (c, setS) => AlertDialog(
        title: const Text('选择要导出的站点'),
        content: SingleChildScrollView(child: Column(
          mainAxisSize: MainAxisSize.min,
          children: _sorted.map((s) => CheckboxListTile(
            dense: true,
            title: Text(s.name),
            value: selected.contains(s.code),
            onChanged: (v) => setS(() {
              v == true ? selected.add(s.code) : selected.remove(s.code);
            }),
          )).toList(),
        )),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('导出')),
        ],
      )),
    );
    if (ok == true && selected.isNotEmpty) {
      await _doExport(_sites.where((s) => selected.contains(s.code)).toList());
    }
  }

  void _about() {
    showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('关于'),
        content: SingleChildScrollView(child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: const [
            Text('论坛签到助手 · Flutter 版 v2.9', style: TextStyle(fontWeight: FontWeight.bold)),
            SizedBox(height: 8),
            Text('核心：可视化框选录制签到脚本。网页 → 框选输入框/按钮 → 指派「填文本 / 点击」→ 重放。'),
            SizedBox(height: 8),
            Text('填字：为有心情/留言的站点开启表情与文本框，脚本里写 {mood}/{message} 即可在重放时替换。'),
            SizedBox(height: 8),
            Text('边界：不绕过验证码/滑块/WAF，不模拟广告，不刷分。需要人工处理的环节由你完成。'),
          ],
        )),
        actions: [TextButton(onPressed: () => Navigator.pop(c), child: const Text('关闭'))],
      ),
    );
  }

  Future<void> _resetSites() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('恢复 13 站样例'),
        content: const Text('用预置的 13 个站点覆盖当前列表（脚本与设置不删除）。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('取消')),
          TextButton(onPressed: () => Navigator.pop(c, true), child: const Text('恢复')),
        ],
      ),
    );
    if (ok == true) {
      setState(() => _sites = store.Storage.presetSites());
      await _persist();
    }
  }
}

/// 站点状态小标签文案
extension _SiteLabel on Site {
  String hasScriptLabel(bool has) => has ? 'Discuz · 已录制脚本' : '未录制签到脚本';
}

class SiteEditDialog extends StatefulWidget {
  final Site? site;
  const SiteEditDialog({Key? key, this.site}) : super(key: key);
  @override
  State<SiteEditDialog> createState() => _SiteEditDialogState();
}

class _SiteEditDialogState extends State<SiteEditDialog> {
  late final TextEditingController _name;
  late final TextEditingController _url;
  late final TextEditingController _sign;
  late final TextEditingController _code;

  @override
  void initState() {
    super.initState();
    final s = widget.site;
    _name = TextEditingController(text: s?.name ?? '');
    _url = TextEditingController(text: s?.url ?? '');
    _sign = TextEditingController(text: s?.signInUrl ?? '');
    _code = TextEditingController(text: s?.code ??
        'S${DateTime.now().millisecondsSinceEpoch.toString().substring(8)}');
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.site == null ? '添加站点' : '编辑站点'),
      content: SingleChildScrollView(child: Column(mainAxisSize: MainAxisSize.min, children: [
        TextField(controller: _name,
            decoration: const InputDecoration(labelText: '站点名称', isDense: true)),
        TextField(controller: _url, keyboardType: TextInputType.url,
            decoration: const InputDecoration(labelText: '打开/登录网址', isDense: true)),
        TextField(controller: _sign, keyboardType: TextInputType.url,
            decoration: const InputDecoration(labelText: '签到页网址（留空=同打开网址）', isDense: true)),
        TextField(controller: _code,
            decoration: const InputDecoration(labelText: '编号', isDense: true)),
      ])),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('取消')),
        TextButton(onPressed: () {
          final name = _name.text.trim();
          final url = _url.text.trim();
          if (name.isEmpty || url.isEmpty) return;
          final base = widget.site;
          Navigator.pop(context, Site(
            code: _code.text.trim().isEmpty ? base?.code ?? 'S?' : _code.text.trim(),
            name: name,
            url: url,
            signInUrl: _sign.text.trim().isEmpty ? url : _sign.text.trim(),
            enabled: base?.enabled ?? true,
            order: base?.order ?? DateTime.now().millisecondsSinceEpoch,
            hasEmoji: base?.hasEmoji ?? false,
            hasText: base?.hasText ?? false,
            mood: base?.mood ?? '开心',
            message: base?.message ?? '',
            emojiList: base?.emojiList ?? <SignEmoji>[],
            cookie: base?.cookie ?? '',
          ));
        }, child: const Text('保存')),
      ],
    );
  }
}
