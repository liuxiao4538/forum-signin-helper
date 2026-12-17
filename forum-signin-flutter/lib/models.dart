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

/// 步骤语义：普通动作 / 点表情 / 点文本框 / 点签到按钮
/// 用于「点表情 → 点文本框 → 点签到按钮」成套流程的展示与排序。
enum StepKind { action, emoji, textField, signButton }

extension StepKindX on StepKind {
  String get wire {
    switch (this) {
      case StepKind.emoji:
        return 'emoji';
      case StepKind.textField:
        return 'text';
      case StepKind.signButton:
        return 'sign';
      default:
        return 'action';
    }
  }

  static StepKind fromWire(String s) {
    switch (s) {
      case 'emoji':
        return StepKind.emoji;
      case 'text':
        return StepKind.textField;
      case 'sign':
        return StepKind.signButton;
      default:
        return StepKind.action;
    }
  }

  String get label {
    switch (this) {
      case StepKind.emoji:
        return '表情';
      case StepKind.textField:
        return '文本框';
      case StepKind.signButton:
        return '签到按钮';
      default:
        return '动作';
    }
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
  StepKind kind; // 步骤语义（表情/文本框/签到按钮/普通动作）

  ScriptStep({
    String? id,
    required this.action,
    required this.selector,
    this.tag = '',
    this.label = '',
    this.value = '',
    this.delayMs = 300,
    this.kind = StepKind.action,
  }) : id = id ?? DateTime.now().microsecondsSinceEpoch.toString();

  Map<String, dynamic> toJson() => {
        'id': id,
        'action': action.wire,
        'selector': selector,
        'tag': tag,
        'label': label,
        'value': value,
        'delayMs': delayMs,
        'kind': kind.wire,
      };

  factory ScriptStep.fromJson(Map<String, dynamic> m) => ScriptStep(
        id: m['id'] as String?,
        action: StepActionX.fromWire((m['action'] as String?) ?? 'click'),
        selector: (m['selector'] as String?) ?? '',
        tag: (m['tag'] as String?) ?? '',
        label: (m['label'] as String?) ?? '',
        value: (m['value'] as String?) ?? '',
        delayMs: (m['delayMs'] as int?) ?? 300,
        kind: StepKindX.fromWire((m['kind'] as String?) ?? 'action'),
      );
}

/// 从网页真实抓取到的表情（不是内置硬编码）
class SignEmoji {
  String label; // 表情名称（alt/title/文字）
  String imgUrl; // 真实图片地址（可能是相对路径，抓取时已尽量转绝对）
  String selector; // 点击该表情的 CSS 选择器
  String value; // 表情写入表单的值（若能读到）

  SignEmoji({
    required this.label,
    required this.imgUrl,
    required this.selector,
    this.value = '',
  });

  Map<String, dynamic> toJson() => {
        'label': label,
        'imgUrl': imgUrl,
        'selector': selector,
        'value': value,
      };

  factory SignEmoji.fromJson(Map<String, dynamic> m) => SignEmoji(
        label: (m['label'] as String?) ?? '',
        imgUrl: (m['imgUrl'] as String?) ?? '',
        selector: (m['selector'] as String?) ?? '',
        value: (m['value'] as String?) ?? '',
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
  List<SignEmoji> emojiList; // 从网站真实抓取的表情（不是内置硬编码）
  String cookie; // 用户粘贴导入的 Cookie 字符串（name=value;...）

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
    List<SignEmoji>? emojiList,
    this.cookie = '',
  }) : emojiList = emojiList ?? <SignEmoji>[];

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
        emojiList: List<SignEmoji>.from(emojiList),
        cookie: cookie,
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
        'emojiList': emojiList.map((e) => e.toJson()).toList(),
        'cookie': cookie,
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
        emojiList: ((m['emojiList'] as List?) ?? [])
            .map((e) => SignEmoji.fromJson(Map<String, dynamic>.from(e)))
            .toList(),
        cookie: (m['cookie'] as String?) ?? '',
      );
}
