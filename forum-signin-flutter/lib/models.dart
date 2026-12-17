/// 数据模型：站点 / 签到脚本 / 脚本步骤
/// 设计原则：脚本由"可视化框选录制"生成，不硬编码任何站点的 DOM 规则。

enum StepAction { fillText, click }

extension StepActionX on StepAction {
  String get label => this == StepAction.fillText ? '填文本' : '点击';
  String get wire => this == StepAction.fillText ? 'fill' : 'click';
  static StepAction fromWire(String s) =>
      s == 'fill' ? StepAction.fillText : StepAction.click;
}

/// 心情选项（表情）。重放时将 {mood} 替换为选中的词。
const List<String> kMoodOptions = <String>[
  '开心', '快乐', '难过', '生气', '苦恼', '尴尬', '疲惫', '思考', '平静', '惊喜',
];

String moodEmoji(String mood) {
  switch (mood) {
    case '开心':
      return '😊';
    case '快乐':
      return '😄';
    case '难过':
      return '😢';
    case '生气':
      return '😠';
    case '苦恼':
      return '😣';
    case '尴尬':
      return '😳';
    case '疲惫':
      return '😩';
    case '思考':
      return '🤔';
    case '平静':
      return '😌';
    case '惊喜':
      return '😲';
    default:
      return '🙂';
  }
}

/// 一个脚本步骤 = 定位到某个网页元素 + 对它做的动作
class ScriptStep {
  String id;
  StepAction action;
  String selector; // CSS 选择器（优先 id，其次稳定 path）
  String tag; // 元素标签，仅供展示
  String label; // 可读名称，如 "用户名输入框"
  String value; // fillText 时填入的文本；支持 {mood} / {message} 占位
  int delayMs; // 执行本步前等待毫秒

  ScriptStep({
    String? id,
    required this.action,
    required this.selector,
    this.tag = '',
    this.label = '',
    this.value = '',
    this.delayMs = 300,
  }) : id = id ?? DateTime.now().microsecondsSinceEpoch.toString();

  Map<String, dynamic> toJson() => {
        'id': id,
        'action': action.wire,
        'selector': selector,
        'tag': tag,
        'label': label,
        'value': value,
        'delayMs': delayMs,
      };

  factory ScriptStep.fromJson(Map<String, dynamic> m) => ScriptStep(
        id: m['id'] as String?,
        action: StepActionX.fromWire((m['action'] as String?) ?? 'click'),
        selector: (m['selector'] as String?) ?? '',
        tag: (m['tag'] as String?) ?? '',
        label: (m['label'] as String?) ?? '',
        value: (m['value'] as String?) ?? '',
        delayMs: (m['delayMs'] as int?) ?? 300,
      );
}

/// 某站点的完整签到脚本
class SignScript {
  String siteCode;
  List<ScriptStep> steps;
  int updatedAt;

  SignScript({
    required this.siteCode,
    List<ScriptStep>? steps,
    int? updatedAt,
  })  : steps = steps ?? <ScriptStep>[],
        updatedAt = updatedAt ?? DateTime.now().millisecondsSinceEpoch;

  Map<String, dynamic> toJson() => {
        'siteCode': siteCode,
        'steps': steps.map((s) => s.toJson()).toList(),
        'updatedAt': updatedAt,
      };

  factory SignScript.fromJson(Map<String, dynamic> m) => SignScript(
        siteCode: (m['siteCode'] as String?) ?? '',
        steps: ((m['steps'] as List?) ?? [])
            .map((e) => ScriptStep.fromJson(Map<String, dynamic>.from(e)))
            .toList(),
        updatedAt: (m['updatedAt'] as int?) ?? 0,
      );
}

/// 站点配置（预置样例可编辑）
class Site {
  String code;
  String name;
  String url; // 打开/登录入口
  String signInUrl; // 签到入口（尽量指向签到页）
  bool enabled; // 显示/隐藏
  int order;

  // —— 站点级「表情 / 文本框」选项 ——
  // 部分站点没有心情选择和留言框；没有的站点在设置里关掉，站点页就不显示。
  bool hasEmoji;
  bool hasText;
  String mood; // 选中的心情（重放时替换 {mood}）
  String message; // 今天想说的话（重放时替换 {message}，留空用全局模板）

  Site({
    required this.code,
    required this.name,
    required this.url,
    required this.signInUrl,
    this.enabled = true,
    this.order = 0,
    this.hasEmoji = false,
    this.hasText = false,
    this.mood = '开心',
    this.message = '',
  });

  Site copy() => Site(
        code: code,
        name: name,
        url: url,
        signInUrl: signInUrl,
        enabled: enabled,
        order: order,
        hasEmoji: hasEmoji,
        hasText: hasText,
        mood: mood,
        message: message,
      );

  Map<String, dynamic> toJson() => {
        'code': code,
        'name': name,
        'url': url,
        'signInUrl': signInUrl,
        'enabled': enabled,
        'order': order,
        'hasEmoji': hasEmoji,
        'hasText': hasText,
        'mood': mood,
        'message': message,
      };

  factory Site.fromJson(Map<String, dynamic> m) => Site(
        code: (m['code'] as String?) ?? '',
        name: (m['name'] as String?) ?? '',
        url: (m['url'] as String?) ?? '',
        signInUrl: (m['signInUrl'] as String?) ?? (m['url'] as String?) ?? '',
        enabled: (m['enabled'] as bool?) ?? true,
        order: (m['order'] as int?) ?? 0,
        hasEmoji: (m['hasEmoji'] as bool?) ?? false,
        hasText: (m['hasText'] as bool?) ?? false,
        mood: (m['mood'] as String?) ?? '开心',
        message: (m['message'] as String?) ?? '',
      );
}
