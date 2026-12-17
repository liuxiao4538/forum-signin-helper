import 'package:flutter/material.dart';
import 'models.dart';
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
        useMaterial3: true,
        colorSchemeSeed: Colors.indigo,
        brightness: Brightness.light,
      ),
      darkTheme: ThemeData(
        useMaterial3: true,
        colorSchemeSeed: Colors.indigo,
        brightness: Brightness.dark,
      ),
      themeMode: _dark ? ThemeMode.dark : ThemeMode.light,
      home: HomeScreen(dark: _dark, onToggleDark: _toggleDark),
    );
  }
}

class HomeScreen extends StatefulWidget {
  final bool dark;
  final ValueChanged<bool> onToggleDark;
  const HomeScreen({Key? key, required this.dark, required this.onToggleDark})
      : super(key: key);

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  List<Site> _sites = <Site>[];
  String _query = '';
  final TextEditingController _search = TextEditingController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  void _load() => setState(() => _sites = store.Storage.loadSites());
  Future<void> _persist() => store.Storage.saveSites(_sites);

  List<Site> get _visible {
    final q = _query.trim().toLowerCase();
    final list = _sites.where((s) {
      if (q.isEmpty) return true;
      return s.name.toLowerCase().contains(q) ||
          s.url.toLowerCase().contains(q) ||
          s.code.toLowerCase().contains(q);
    }).toList();
    list.sort((a, b) => a.order.compareTo(b.order));
    return list;
  }

  void _open(Site site, {bool atSignIn = false}) {
    Navigator.push(
      context,
      MaterialPageRoute(
        builder: (_) => WebViewPage(site: site, startAtSignIn: atSignIn),
      ),
    );
  }

  void _addSite() async {
    final site = await showDialog<Site>(
      context: context,
      builder: (_) => const SiteEditDialog(),
    );
    if (site != null) {
      setState(() => _sites.add(site));
      await _persist();
    }
  }

  void _editSite(Site site) async {
    final edited = await showDialog<Site>(
      context: context,
      builder: (_) => SiteEditDialog(site: site),
    );
    if (edited != null) {
      setState(() {
        final i = _sites.indexWhere((s) => s.code == site.code);
        if (i >= 0) _sites[i] = edited;
      });
      await _persist();
    }
  }

  void _deleteSite(Site site) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('删除 ${site.name}？'),
        content: const Text('仅从列表移除，站点脚本仍保留但不可见。'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(c, false),
              child: const Text('取消')),
          TextButton(
              onPressed: () => Navigator.pop(c, true),
              child: const Text('删除')),
        ],
      ),
    );
    if (ok == true) {
      setState(() => _sites.removeWhere((s) => s.code == site.code));
      await _persist();
    }
  }

  void _resetSites() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('恢复 13 站样例'),
        content: const Text('将用预置的 13 个站点覆盖当前列表（脚本不会删除）。'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(c, false),
              child: const Text('取消')),
          TextButton(
              onPressed: () => Navigator.pop(c, true),
              child: const Text('恢复')),
        ],
      ),
    );
    if (ok == true) {
      setState(() => _sites = store.Storage.presetSites());
      await _persist();
    }
  }

  void _about() {
    showDialog(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('关于'),
        content: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: const [
              Text('论坛签到助手 · Flutter 版 v1.0.0',
                  style: TextStyle(fontWeight: FontWeight.bold)),
              SizedBox(height: 8),
              Text('核心：可视化框选录制签到脚本。打开站点网页 → 框选输入框/按钮'
                  ' → 指派「填文本 / 点击」→ 一键重放。'),
              SizedBox(height: 8),
              Text('脚本按你显式选中的元素生成，不含任何站点专用 DOM 规则。'),
              SizedBox(height: 8),
              Text('边界：不绕过验证码/滑块/WAF，不模拟广告，不刷分。'
                  '需要人工处理的环节由你自己完成。'),
              SizedBox(height: 8),
              Text('源码：forum-signin-flutter/；资料见资产「签到助手」。'),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c), child: const Text('关闭')),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('论坛签到助手'),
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
      floatingActionButton: FloatingActionButton(
        onPressed: _addSite,
        child: const Icon(Icons.add),
      ),
      body: Column(
        children: [
          _header(cs),
          Expanded(child: _list()),
        ],
      ),
    );
  }

  Widget _header(ColorScheme cs) {
    final hasScript =
        _sites.where((s) => store.Storage.hasScript(s.code)).length;
    return Container(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('一个 App 管理多个论坛 · 框选网页元素生成签到脚本',
              style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant)),
          const SizedBox(height: 8),
          TextField(
            controller: _search,
            decoration: InputDecoration(
              hintText: '搜索站点名 / 网址 / 编号',
              prefixIcon: const Icon(Icons.search),
              isDense: true,
              border:
                  OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
            ),
            onChanged: (v) => setState(() => _query = v),
          ),
          const SizedBox(height: 6),
          Row(
            children: [
              Chip(
                avatar: const Icon(Icons.dns_outlined, size: 14),
                label: Text('站点 ${_sites.length}'),
              ),
              const SizedBox(width: 8),
              Chip(
                avatar: const Icon(Icons.description_outlined, size: 14),
                label: Text('已录制脚本 $hasScript'),
              ),
              const Spacer(),
              TextButton.icon(
                icon: const Icon(Icons.restore, size: 14),
                label: const Text('恢复样例'),
                onPressed: _resetSites,
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _list() {
    final list = _visible;
    if (list.isEmpty) {
      return Center(
          child: Text(_query.isEmpty ? '没有站点，点右下角 + 添加' : '没有匹配的站点'));
    }
    return ListView.builder(
      padding: const EdgeInsets.fromLTRB(12, 4, 12, 80),
      itemCount: list.length,
      itemBuilder: (c, i) => _siteCard(list[i]),
    );
  }

  Widget _siteCard(Site site) {
    final cs = Theme.of(context).colorScheme;
    final hasScript = store.Storage.hasScript(site.code);
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(
                  backgroundColor: cs.primaryContainer,
                  child: Text(site.name.isNotEmpty ? site.name[0] : '?',
                      style: TextStyle(color: cs.onPrimaryContainer)),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(site.name,
                          style: const TextStyle(
                              fontSize: 15, fontWeight: FontWeight.bold)),
                      Text(site.url,
                          style: TextStyle(
                              fontSize: 11, color: cs.onSurfaceVariant),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis),
                    ],
                  ),
                ),
                if (hasScript)
                  Chip(
                    label: const Text('有脚本'),
                    visualDensity: VisualDensity.compact,
                    avatar: Icon(Icons.check_circle, size: 13, color: cs.primary),
                  ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: ElevatedButton.icon(
                    icon: const Icon(Icons.play_arrow, size: 16),
                    label: const Text('打开 / 签到'),
                    onPressed: site.enabled ? () => _open(site) : null,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: OutlinedButton.icon(
                    icon: const Icon(Icons.login, size: 16),
                    label: const Text('签到页'),
                    onPressed:
                        site.enabled ? () => _open(site, atSignIn: true) : null,
                  ),
                ),
              ],
            ),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Text('编号 ${site.code}',
                    style:
                        TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
                Row(
                  children: [
                    Switch(
                      value: site.enabled,
                      onChanged: (v) async {
                        setState(() => site.enabled = v);
                        await _persist();
                      },
                    ),
                    IconButton(
                      tooltip: '编辑',
                      icon: const Icon(Icons.edit_outlined, size: 18),
                      onPressed: () => _editSite(site),
                    ),
                    IconButton(
                      tooltip: '删除',
                      icon: const Icon(Icons.delete_outline, size: 18),
                      onPressed: () => _deleteSite(site),
                    ),
                  ],
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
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
    _code = TextEditingController(
        text: s?.code ??
            'S${DateTime.now().millisecondsSinceEpoch.toString().substring(8)}');
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.site == null ? '添加站点' : '编辑站点'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: _name,
              decoration:
                  const InputDecoration(labelText: '站点名称', isDense: true),
            ),
            TextField(
              controller: _url,
              decoration: const InputDecoration(
                  labelText: '打开/登录网址', isDense: true),
              keyboardType: TextInputType.url,
            ),
            TextField(
              controller: _sign,
              decoration: const InputDecoration(
                  labelText: '签到页网址（可留空=同打开网址）', isDense: true),
              keyboardType: TextInputType.url,
            ),
            TextField(
              controller: _code,
              decoration: const InputDecoration(labelText: '编号', isDense: true),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('取消')),
        TextButton(
          onPressed: () {
            final name = _name.text.trim();
            final url = _url.text.trim();
            if (name.isEmpty || url.isEmpty) return;
            final base = widget.site;
            Navigator.pop(
              context,
              Site(
                code: _code.text.trim().isEmpty
                    ? base?.code ?? 'S?'
                    : _code.text.trim(),
                name: name,
                url: url,
                signInUrl: _sign.text.trim().isEmpty ? url : _sign.text.trim(),
                enabled: base?.enabled ?? true,
                order: base?.order ?? DateTime.now().millisecondsSinceEpoch,
              ),
            );
          },
          child: const Text('保存'),
        ),
      ],
    );
  }
}
