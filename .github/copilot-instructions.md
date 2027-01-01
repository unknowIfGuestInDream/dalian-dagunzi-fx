# Copilot 系统设定与上下文说明

> 本文档是本项目的**长期开发规范**：既是「大连打滚子」业务规则的事实来源，也是 AI / UI / 动画 / 性能 / 测试 / 架构的开发约束。所有条目均结合真实源码（指明文件/类/方法）给出，须可执行、可核对，禁止空泛原则。详细问题台账与升级方案见 `docs/技术审计与升级规划.md`，业务规则细则见 `docs/规则.md`。

## 核心约束

- **语言要求**：在此仓库的所有对话、代码注释、Commit Message、PR 描述等，必须 100% 使用中文输出。
- **事实来源（Source of Truth）层级**：业务规则以 `docs/规则.md` 与本文档「领域驱动设计」节为准；技术现状、问题台账（编号 `RULE-/AI-/UI-/ANI-/PERF-/ARCH-/TEST-`）与升级方向以 `docs/技术审计与升级规划.md` 为准。本文档须与上述文档保持一致，任一方变更须同步。
- **重构基准**：重构核心逻辑（发牌、出牌校验、计分、进贡、升级等）时，以上述规则为唯一依据。代码与**明确**规则冲突时，覆盖重写代码使其符合规则；但当**规则文档之间、或规则与代码/测试之间存在歧义或矛盾**时，**只报告矛盾、不得自行选择一种实现覆盖其他实现**（见「禁止未经验证的规则修改与破坏性重构」节，典型如审计 RULE-04 进贡方向待裁定）。

## 技术栈与项目结构

- **技术栈**：Java 25（Gradle toolchain）、libGDX 1.14.2 + Scene2D + LWJGL3 + FreeType、JUnit 5（`6.1.3`）+ JaCoCo。桌面入口 `lwjgl3.DesktopLauncher` → `DaGunZiGame`；版本 2.0.0（自此由 JavaFX 迁移到 libGDX）。
- **分层（必须维持）**：框架无关的核心逻辑与 UI 严格解耦，是本项目最重要的架构优点，任何改动不得破坏：
  - 框架无关（禁止引入 libGDX/UI 依赖）：`model`（领域值对象 `Card`/`Deck`/`Rank`/`Suit`/`PlayType`）、`engine`（规则引擎聚合根）、`ai`（三档策略）、`tracker`（记牌器）。
  - UI 层（libGDX）：`screen`（`GameScreen`/`MenuScreen`/`RulesScreen`）、`ui`（`Assets`/`CardActor`/`Dialogs`/`UiUtils`/`BaseStageScreen`）、`config`（`AppConfig`）、`lwjgl3`（入口）。
- **常用命令**（均为仓库已有能力，勿新增工具链）：`./gradlew test`（跑 JUnit，`finalizedBy` 自动产出覆盖率报告）、`./gradlew build`（编译 + 测试 + license 头校验 + 组装 `build/app`）、`./gradlew run`（运行桌面游戏）。

## PR规范
在PR输出comment时使用中文

## 领域驱动设计（DDD）及业务规则建模指南

为了方便重构，请仔细阅读并理解以下"大连打滚子"的核心业务规则，在重写领域模型（Domain Models）时严格遵守：

### 1. 核心常量与牌型限制

- **卡牌总数**：3副牌，共 162 张。
- **玩家数量**：4人，每人 39 张，底牌 6 张。
- **特殊牌型定义**：
  - 棒子（对子）：2张相同花色且相同点数的牌（如2张红桃5）。
  - 滚子（三条）：3张相同花色且相同点数的牌（如3张红桃5）。
- **【极其重要】出牌限制**：
  - 绝对禁止出顺子（如34567）、拖拉机/连对（如3344）和泰坦尼克/连三条（如555666）。
  - 绝对禁止甩牌。

### 2. 核心状态机与阶段

游戏流转必须包含以下阶段，并在状态机中严格管控：

- **发牌（Dealing）**：分发 162 张牌。
- **叫主（Calling Trump）/定庄**：
  - 首局：谁先亮大王谁坐庄，主牌花色随机。
  - 非首局：庄家由**分数**决定（庄家队赢→搭档/对门继续坐庄；抓分方≥120 反庄→闲家坐庄，不被抢占）；该庄家用自己持有的当前级牌叫主——持某门级牌（≥1 张）才能叫该门作主，无任何级牌则由底牌定主。
- **埋底/扣王（Burying Cards）**：庄家拿 6 张底牌，并重新埋入 6 张。允许扣王（将王牌埋入底牌）。
- **出牌（Playing）**：必须跟领出的花色，没有该花色才能垫牌。主牌最大者赢下该墩。
- **计分（Scoring）**：基础分值：5=5分，10=10分，K=10分。单局总分 = 300分。
- **结算进贡与升级（Settlement）**：计算双方分数与惩罚。

### 3. 计分与升级计算公式

当前局由庄家（跑分方）与闲家（抓分方）对抗。120分为核心分水岭。

**分数判定**：

- 若闲家得分 < 120 分 且 庄家保底（庄家或其队友赢最后一墩）：庄家队升级（基础1级 + 扣王级）。
- 若闲家得分 < 120 分 但 保底失败（闲家抠底但没够120）：庄家只换庄、不升级。
- 若闲家得分 ≥ 120 分：触发反庄（闲家变庄家），但**反庄本身不升级**，各队按自己当前级牌打（闲家打3当庄后仍打3，issue #221）。
- 若闲家得分 ≥ 120 分 且 最后一回合抠底：额外再升1级（反庄本身不升级，故抠底时闲家共升1级）。

**扣王加成（Joker Bonus）**：

- 扣大王：附带 2 级 / 2 血。
- 扣小王：附带 1 级 / 1 血。
- 扣王后升的级数直接叠加给胜利方（注：若扣王方失败，即"扣王失败"，不但不加级，还要进行额外的进贡惩罚）。

### 4. 进贡/喝血规则

进贡在下一局发牌前执行，贡牌从手牌中最大的牌开始上给上一局的赢家（或庄家）。计算公式包含两部分：

**分数惩罚差（针对闲家/抓分方表现）**：

- 极差（低于80分）：每少10分，闲家下轮多进1个贡。（例：70分进1贡，0分进8贡）。
- 极好（大于150分）：从150分起，每多10分，多吃庄家1个血/贡。

**扣王失败惩罚**：

- 庄家扣王但闲家得分 ≥ 120；或闲家扣王但得分 < 120。
- 惩罚代价：1张扣下的大王 = 进2张贡；1张扣下的小王 = 进1张贡。下一局由扣王失败的玩家进给胜利方。

## 架构设计与重构约束

- **引擎为自洽聚合根**：所有规则（叫主资格、升级写回 `teamLevels`、进贡方向、活/死棒校验、计分）必须在 `engine` 内闭环，UI 只读状态、只发意图。升级写回已收敛进引擎唯一结算入口 `GameEngine.calculateRoundResult()`（`applyLevelUpgrade`，以 `roundResultApplied` 保证幂等），UI 只读 `isGameWon()`/`resetLevelsForNewGame()` 与结算结果、不再直接改级牌（原 RULE-01/ARCH-01「升级逻辑写在 UI」已修复）；但 `getTeamLevels()` 仍返回可变数组、`restartCurrentRound` 仍经它初始化级牌（ARCH-04 待办），勿新增经它直接改级牌的 UI 逻辑。
- **封装**：引擎 getter（`getTeamLevels()`/`getKitty()`/`getCurrentTrickCards()`）不得返回可被外部篡改的内部可变引用（ARCH-04）；提供受控修改 API，必要时返回副本/不可变视图。
- **先收敛规则，再拆 UI**：`GameScreen`（1527 行）承载 UI 搭建 + 布局 + 流程状态机 + 动画 + 记牌器计算（ARCH-02）。拆分前必须先「规则收敛进引擎」，否则会把规则逻辑连同 UI 一起搬运、放大回归面。目标拆分：`TableView`/`TrackerView`/`TableAnimator`/`RoundFlowController`（审计 C 节）。
- **不引入重框架**：只用 libGDX 原生能力（Scene2D `Action`/`Table`、`Executor`、`postRunnable`）落地目标，禁止引入 ECS/DI 等重框架（「不为复杂而复杂」）。
- **不留死代码**：新增代码不得制造死枚举/死分支；清理须确认无调用方（现存 `PlayType.PAIR`、`GamePhase.TRIBUTE`、`GameEngine.allHandsEmpty()`、`playerHasBigJoker` 等，ARCH-03/RULE-06——启用或删除，二选一）。

## AI 算法开发规范

- **三档能力边界（质量差异，而非仅算力差异）**：
  - `EasyAI`：纯启发式，只看当前墩，不依赖记牌器。
  - `MediumAI`：组合 `EasyAI` + `CardTracker`（boss 兑现、缺门推断、安全给分）。
  - `HardAI`：SO-ISMCTS（单观察者信息集蒙特卡洛树搜索，入口 `ismctsSearch`，内部类 `ISMCTSNode`）+ 更强 rollout + 多局视野。
  - 三者均实现 `AIStrategy`，以**组合而非继承**复用（勿改为继承）。README 对 HardAI 的算法描述须与代码一致（现为 SO-ISMCTS，非 PIMC，RULE-05）。
- **不得阻塞渲染线程**：AI 决策是重计算（`HardAI` 上限 `TIME_LIMIT_MS=1500`）。现状经 `GameScreen.schedule`（= `stage.addAction`）在 GL 线程执行会卡 UI（AI-01/PERF-01，P0）。新增/修改 AI 调用须放后台线程，`Gdx.app.postRunnable` 回主线程落子；禁止在渲染线程新增重搜索。
- **可复现**：搜索预算以**迭代数为主控** + 墙钟兜底（勿只用墙钟，AI-02）；随机性须可注入种子（`ThreadLocalRandom`/`shuffle` 会不可复现，TEST-04），测试用固定种子。
- **记牌器双约束**：`CardTracker.cardPlayed(card, playerIndex)` 现**丢弃** `playerIndex`（AI-06）；增强对手推断/确定化须按「每位玩家已出牌 + 缺门」双约束发牌，勿退回全局已出牌集合。
- **共享评估、拒绝重复**：抽取共享 `TrickContext`/评估工具复用，禁止在 Easy/Medium 间复制启发式（现有 `getCurrentTrickWinnerStrength`≈`getCurrentWinningStrength`、两处 `calculateCurrentTrickPoints` 重复，AI-07）。
- **语义化判定优先**：避免与 `TrumpInfo.getCardStrength` 绝对数值强绑定的魔法阈值（如 `EasyAI.SMALL_TRUMP_THRESHOLD=950`，AI-08），优先用 `isTrump`/牌型/点数语义判定。
- **收益可验证**：任何 AI 改动须以 AI 自对弈胜率/耗时为准绳（固定种子，预期 Hard > Medium > Easy 单调，TEST-02），不得「为用复杂算法而用」；搜索内禁止静默吞异常（`catch{continue}`）与随机截断候选（AI-09）。

## UI/UX 与动画设计规范

- **设计 token 单一来源**：颜色/字号/间距/圆角集中管理。已落地 `ui/DesignTokens`（主题无关：间距 `SPACE_*`、字号 `FONT_*`、卡牌尺寸、花色 `HEART`/`SPADE` 与控件色 `GOLD`/`GOLD_BTN`/`DANGER` 等；`Assets.GOLD`/`HEART_COLOR` 等常量现委托于此）与 `ui/Theme`（主题相关，见下条）。禁止在 `CardActor`/`GameScreen` 内联散落硬编码颜色与魔法坐标（UI-02/UI-04），新增视觉元素一律从 `DesignTokens`/`Theme` 取值（见审计 E 节）。
- **主题适配**：深/浅主题须同等质量。文字颜色不得恒为 `Color.WHITE`（浅色桌布下对比度差，UI-01）。已落地 `ui/Theme`：背景/面板/前景/次级前景/强调/状态色随主题切换（深色→亮字金色、浅色→深字深琥珀 + 加深面板），桌面浮动文字经 `Theme.FOREGROUND`/`ACCENT`/`STATUS` 取色；`BaseStageScreen` 在构造与 `show` 时 `Theme.refresh()` 按 `AppConfig.isDarkTheme()` 同步。新增主题相关色一律加到 `Theme` 并补 `ThemeTest`。
- **自适应布局**：优先用 Scene2D `Table`/`Container` + 间距 token，替代绝对坐标与 `Math.min` 手动防重叠 hack，覆盖常见分辨率与高 DPI（UI-02）。
- **字体/字形**：保留「程序化 Pixmap 纹理绘制花色 ♠♥♦♣★ + 增量 FreeType 中文字体」方案（规避缺字形显示方块）；文本标记禁用 emoji/非 BMP 字符（中文字体无字形会显示方块），状态文本用中文花色名（如「黑桃A」）。
- **动画以完成事件驱动**：流程推进须由动画 `Action` 完成回调驱动，而非固定秒数 `schedule`（机器卡顿时会「动画未播完状态已切」，ANI-01）；`schedule` 仅用于纯展示停留（如 banner）。
- **动画期间加锁 + 增量更新**：动画进行时禁用会触发全量重建的刷新/点击；手牌改增量更新，禁止用 `handGroup.clearChildren()` 全量重建打断进行中的发牌动画（ANI-02/ANI-03）。
- **生命周期**：横幅/临时 Actor 放专用层，换屏/新局/`resize` 统一清理，避免残留（ANI-04）。

## 性能优化规范

- **渲染线程零重计算**：目标稳定 60 FPS，AI 决策期间不得掉帧；AI 后台执行（PERF-01，见 AI 节）是最高优先级性能项。
- **有基准再优化**：性能改动须以固定种子基准（搜索吞吐/决策耗时上限，TEST-03）为依据，禁止无数据的「过度工程」（卡牌图集化/Actor 池化等属锦上添花，当前手牌 ≤39 规模尚可，勿在 P0/P1 前投入）。
- **增量而非全量重建**：高频刷新路径禁止全量重建——记牌面板一次建表后仅 `setText`（现状 `GameScreen.updateTrackerPanel` 每次 `clearChildren` 重建 70+ Label，PERF-02）；手牌/出牌区优先增量更新或 Actor 池化。
- **复用临时对象**：热路径（`CardActor.draw` 每帧每张牌）禁止新建临时对象（现状 `batch.getColor().cpy()`），改用缓存复用，降低 GC 压力（PERF-03）。
- **搜索状态轻量化**：AI 搜索避免每迭代 `GameEngine.copy()` 全量深拷贝 + 重采样；引入 `applyMove/undoMove` 或快照复用（PERF-04/AI-03）。
- **资源释放**：维持现有正确的 dispose 顺序（`Assets.dispose` 先释放字体再释放 generator、Pixmap 均 dispose、`switchScreen` 释放旧屏），新增资源须纳入 dispose。

## 自动化测试与质量门禁

- **测试框架**：JUnit 5 + JaCoCo，聚焦框架无关核心逻辑（`engine`/`ai`/`model`/`tracker`），UI 无自动化测试（符合预期）。运行 `./gradlew test`（自动产出覆盖率 `build/reports/jacoco/test/html/index.html`）。
- **改动必带测试**：修改规则/引擎/AI/记牌器逻辑必须新增或更新对应测试，并与现有测试风格一致（规则规格 `DaGunZiRulesTest`、引擎 `GameEngineTest`、结算 `RoundResultTest`、主牌 `TrumpInfoTest`、AI `EasyAITest`/`MediumAITest`/`HardAITest`/`AIMultiCardTest`）。禁止为「让测试通过」而删除/弱化既有测试。
- **规则边界必测**：补齐并维持规则边界测试——连续多局升级后级牌正确变化（防 RULE-01）、叫主资格校验（RULE-02）、死棒且同花色不足分支（RULE-03）、计分 300 / 进贡 / 扣王公式。
- **可复现**：AI 测试注入固定随机种子，保证可复现与可回归（TEST-04）。
- **CI 质量门禁（`.github/workflows/`，PR 目标分支 `master`，不得绕过）**：
  - `gradle.yml`：三平台（ubuntu/macos/windows）JDK 25 `./gradlew build -x test` + `./gradlew test jacocoTestReport`，发布测试报告与覆盖率；本地须先过 `./gradlew build` 再提交。
  - `dependency-review.yml`：依赖变更安全审查，`fail-on-severity: high`，拒绝 GPL/AGPL 许可证；新增/升级依赖前先查漏洞。
  - `check-aliyun-maven.yml`：校验依赖可从阿里云镜像获取——`build.gradle` 依赖须用单行 `implementation 'group:artifact:version'` 格式，CI 正则才能解析。
- **license 头**：所有 `*.java` 必须带 `license-header.txt` 头（`strictCheck=true`），否则 `build` 失败。
- **构建安全（勿回退）**：维持 `build.gradle` 既有漏洞规避——排除 license 插件传递的漏洞版 `plexus-utils` 与整组 `spring`、改用已修复版本，`resolutionStrategy` 强制 `org.lwjgl` 3.3.6 适配 JDK 25；`springCoreVersion` 仅用于 buildscript、不进入运行时依赖。所有 `JavaCompile` 须保持 `options.encoding='UTF-8'`（中文/花色字面量在 GBK 默认编码的 Windows 上也正确编译）。

## 禁止未经验证的规则修改与破坏性重构

- **禁止擅自改规则**：不得在无依据下修改游戏规则、计分/进贡/升级公式或牌型判定。规则以 `docs/规则.md` + 本文档「领域驱动设计」节为唯一来源。
- **矛盾只报告、不覆盖**：规则文档之间、或规则与代码/测试之间存在歧义/矛盾时，**先报告矛盾与影响，不得自行选择一种实现覆盖其他实现**；需规则作者拍板的问题（典型如 RULE-04 进贡方向/封顶口径）必须先确认再实现。
- **禁止破坏性「修复」**：不得通过删功能、删/改既有测试、弱化校验来规避 Bug。核心逻辑的现有测试是重构安全网，重构后须保证其全绿、行为不劣于基线。
- **破坏性重构需护航**：大改必须有测试基线（AI 用自对弈胜率，引擎用规则测试）；在无测试覆盖区（UI/动画）做大改前，先补齐必要可测试性，分阶段、可回退推进（审计 H 节分阶段计划：阶段 1 规则一致性是后续一切改动的前提）。
- **文档一致性**：改动规则/算法后，同步更新 `docs/规则.md`、`docs/技术审计与升级规划.md`、`README.md` 与本文档，避免文档与代码漂移（如 RULE-05 README 过时）。

## 工作要求

- 每次改动前，先核对本文档：业务规则（DDD 节）、相关开发规范（架构 / AI / UI / 动画 / 性能 / 测试）与禁止项，并确保重构后的类结构、校验器（Validator）、计分服务（Scoring Service）完全符合大连打滚子规范。
- 优先级参考审计「分阶段实施计划」（H 节）与「最终建议」（I 节）：先用规则一致性闭环（阶段 1）、AI 隔离渲染线程（阶段 2）打地基，再以自对弈基线驱动 AI/UI 升级。
- 所有建议与修改必须**结合实际项目代码**（指明文件/类/方法），不输出空泛原则；在所有对话与代码重构中保持使用中文。
