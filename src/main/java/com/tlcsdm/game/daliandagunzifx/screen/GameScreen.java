/*
 * Copyright (c) 2027 unknowIfGuestInDream.
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 *     * Neither the name of unknowIfGuestInDream, any associated website, nor the
 * names of its contributors may be used to endorse or promote products
 * derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL UNKNOWIFGUESTINDREAM BE LIABLE FOR ANY
 * DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.tlcsdm.game.daliandagunzifx.screen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Container;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.tlcsdm.game.daliandagunzifx.DaGunZiGame;
import com.tlcsdm.game.daliandagunzifx.ai.AILevel;
import com.tlcsdm.game.daliandagunzifx.ai.AIStrategy;
import com.tlcsdm.game.daliandagunzifx.ai.EasyAI;
import com.tlcsdm.game.daliandagunzifx.ai.HardAI;
import com.tlcsdm.game.daliandagunzifx.ai.MediumAI;
import com.tlcsdm.game.daliandagunzifx.config.AppConfig;
import com.tlcsdm.game.daliandagunzifx.engine.GameEngine;
import com.tlcsdm.game.daliandagunzifx.engine.GamePhase;
import com.tlcsdm.game.daliandagunzifx.engine.Player;
import com.tlcsdm.game.daliandagunzifx.engine.RoundResult;
import com.tlcsdm.game.daliandagunzifx.engine.TrumpInfo;
import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.Suit;
import com.tlcsdm.game.daliandagunzifx.tracker.CardTracker;
import com.tlcsdm.game.daliandagunzifx.ui.Assets;
import com.tlcsdm.game.daliandagunzifx.ui.BaseStageScreen;
import com.tlcsdm.game.daliandagunzifx.ui.CardActor;
import com.tlcsdm.game.daliandagunzifx.ui.DesignTokens;
import com.tlcsdm.game.daliandagunzifx.ui.Dialogs;
import com.tlcsdm.game.daliandagunzifx.ui.Theme;
import com.tlcsdm.game.daliandagunzifx.ui.UiUtils;

/**
 * 游戏主界面：复刻完整的大连打滚子对局流程（发牌、叫主、进贡、埋底、出牌、计分、升级），
 * 以 Scene2D 绝对定位渲染牌桌、手牌、出牌区、信息面板与记牌器。
 *
 * @author unknowIfGuestInDream
 */
public class GameScreen extends BaseStageScreen {

    private static final Logger log = LoggerFactory.getLogger(GameScreen.class);

    private static final float CARD_W = CardActor.CARD_WIDTH;
    private static final float CARD_H = CardActor.CARD_HEIGHT;
    private static final float OVERLAP = 25f;
    private static final float AI_BIDDING_DELAY = 0.5f;
    /** AI 之间进贡/回贡时，进贡牌在牌桌中央停留的秒数，便于玩家看清上贡了哪些牌。 */
    private static final float TRIBUTE_DISPLAY_SECONDS = 1.8f;
    /** 非首局叫主所需的同花色当前级牌张数（规则：2 张或以上才能叫主）。 */
    private static final int NON_FIRST_TRUMP_MIN = 2;
    /** 顶部状态栏横向空档的最小宽度下限（仅作极端窄窗的兜底夹取，正常窗口取实际空档宽度）。 */
    private static final float STATUS_MIN_BAND_WIDTH = 120f;

    private Player[] players;
    private CardTracker cardTracker;
    private AIStrategy aiStrategy;
    private GameEngine engine;
    private final AppConfig config = AppConfig.getInstance();

    // AI 后台执行器：ISMCTS 等重计算在此单线程上运行，经 Gdx.app.postRunnable 回主线程落子，
    // 避免阻塞渲染线程（PERF-01/AI-01）。守护线程，随 JVM 退出，并在 dispose 时显式关闭。
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "dgz-ai-worker");
        t.setDaemon(true);
        return t;
    });
    // 屏幕是否已销毁（volatile：后台线程据此在回主线程前短路，避免操作已释放的舞台）。
    private volatile boolean disposed;
    // AI 出牌请求序号（仅主线程读写）：每次调度 AI 决策自增，换局/重开时作废旧的在途结果，
    // 保证后台返回的决策只在仍然有效时才落子。
    private int aiTurnToken;
    // 当前在途的 AI 决策任务（仅主线程读写）：换局/重开/重新提交/销毁时取消，避免新回合排在过时搜索之后。
    private Future<?> aiTaskFuture;

    // 顶层容器
    private final Group centerGroup = new Group();
    private final Group trickGroup = new Group();
    private final Group handGroup = new Group();

    // 文本标签
    private Label statusLabel;
    private Container<Label> statusContainer;
    private Label roundLabel;
    private Label trumpLabel;
    private Label dealerLabel;
    private Label scoreLabel;
    private Label tributeLabel;
    private Label teamLevelLabel;
    private final Label[] playerNameLabels = new Label[4];

    private Table infoPanel;
    private Table trackerTable;
    private Table toolbar;
    private TextButton trackerToggleBtn;
    private Table actionTable;
    private TextButton primaryBtn;

    // 交互状态
    private final List<Card> selectedKittyCards = new ArrayList<>();
    // 本局最初发到的 6 张底牌（埋底前的原始底牌），用于"查看底牌"规则
    private final List<Card> originalKitty = new ArrayList<>();
    private final List<Card> selectedPlayCards = new ArrayList<>();
    private boolean waitingForHumanPlay;
    private boolean waitingForKitty;
    private boolean waitingForTributeReturn;
    private int currentHighlightIdx = -1;

    // 进贡流程临时状态
    private final List<Integer> pendingTributeGivers = new ArrayList<>();
    private final List<Card> pendingTributeGiveCards = new ArrayList<>();
    private final List<Card> tributeDisplayCards = new ArrayList<>();
    private int tributeReturnCount;
    private StringBuilder tributeMessages;
    private Runnable tributeOnComplete;

    // 中央展示内容（用于窗口尺寸变化时重绘）
    private String centerTitle;
    private List<Card> centerCards;
    private boolean centerFaceUp;

    private float viewW;
    private float viewH;

    public GameScreen(DaGunZiGame game) {
        super(game);
        buildUi();
        startGame();
    }

    // ======================== 界面搭建 ========================

    private void buildUi() {
        stage.addActor(centerGroup);
        stage.addActor(trickGroup);
        stage.addActor(handGroup);

        statusLabel = new Label("", assets.getLabelStyle());
        statusLabel.setColor(Theme.STATUS);
        // 顶部居中、自动换行：限定在工具栏与信息面板之间的空档内换行，避免小屏/长文案时溢出到
        // 左上角按钮或右上角信息面板之上（issue #219）。顶对齐使文字向下生长、不会越过屏幕上边缘。
        statusLabel.setAlignment(Align.top);
        statusLabel.setWrap(true);
        // 用带裁剪的容器承载状态文本：换行超出容器高度的部分被裁掉，不会覆盖玩家名牌/牌桌（CodeRabbit）。
        statusContainer = new Container<>(statusLabel);
        statusContainer.fill();
        statusContainer.setClip(true);
        stage.addActor(statusContainer);

        buildInfoPanel();
        buildTracker();
        buildToolbar();

        actionTable = new Table();
        stage.addActor(actionTable);

        for (int i = 0; i < 4; i++) {
            Label l = new Label("", assets.getLabelStyle());
            playerNameLabels[i] = l;
            stage.addActor(l);
        }
    }

    private void buildInfoPanel() {
        infoPanel = new Table();
        infoPanel.setBackground(assets.drawable(Theme.PANEL));
        infoPanel.pad(10);
        infoPanel.defaults().left().padBottom(2);
        roundLabel = smallLabel();
        trumpLabel = smallLabel();
        dealerLabel = smallLabel();
        scoreLabel = smallLabel();
        tributeLabel = smallLabel();
        teamLevelLabel = smallLabel();
        infoPanel.add(roundLabel).row();
        infoPanel.add(trumpLabel).row();
        infoPanel.add(dealerLabel).row();
        infoPanel.add(scoreLabel).row();
        infoPanel.add(tributeLabel).row();
        infoPanel.add(teamLevelLabel).row();
        stage.addActor(infoPanel);
    }

    private void buildTracker() {
        trackerTable = new Table();
        trackerTable.setBackground(assets.drawable(Theme.PANEL));
        trackerTable.pad(6);
        stage.addActor(trackerTable);
    }

    /** 工具栏记牌器开关按钮的文案，随当前显示状态切换。 */
    private String trackerToggleText() {
        return config.isTrackerEnabled() ? "记牌器：开" : "记牌器：关";
    }

    /** 切换记牌器显示/隐藏，并刷新面板与右侧玩家名牌位置，避免重合。 */
    private void toggleTracker() {
        config.setTrackerEnabled(!config.isTrackerEnabled());
        if (trackerToggleBtn != null) {
            trackerToggleBtn.setText(trackerToggleText());
        }
        updateTrackerPanel();
    }

    private void buildToolbar() {
        toolbar = new Table();
        toolbar.defaults().padRight(DesignTokens.SPACE_S);
        toolbar.add(UiUtils.button("规则", assets.getButtonStyle(),
            () -> game.setScreen(new RulesScreen(game, this)))).width(90).height(40);
        toolbar.add(UiUtils.button("看底牌", assets.getButtonStyle(), this::viewKittyByRule))
            .width(90).height(40);
        trackerToggleBtn = UiUtils.button(trackerToggleText(), assets.getButtonStyle(),
            this::toggleTracker);
        toolbar.add(trackerToggleBtn).width(120).height(40);
        toolbar.add(UiUtils.button("重开本局", assets.getButtonStyle(),
            () -> Dialogs.showConfirm(stage, assets, "重开本局", "确定重新开始本局吗？", this::restartCurrentRound)))
            .width(110).height(40);
        toolbar.add(UiUtils.button("返回菜单", assets.getButtonStyle(),
            () -> Dialogs.showConfirm(stage, assets, "返回菜单", "确定返回主菜单吗？当前进度将丢失。",
                () -> game.switchScreen(new MenuScreen(game))))).width(110).height(40);
        stage.addActor(toolbar);
    }

    private Label smallLabel() {
        return new Label("", assets.getLabelStyleSmall());
    }

    // ======================== 布局 ========================

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        doLayout(width, height);
    }

    private void doLayout(float w, float h) {
        viewW = w;
        viewH = h;
        centerGroup.setBounds(0, 0, w, h);
        trickGroup.setBounds(0, 0, w, h);
        handGroup.setBounds(0, 0, w, h);

        infoPanel.pack();
        infoPanel.setPosition(w - infoPanel.getWidth() - DesignTokens.SPACE_M,
            h - infoPanel.getHeight() - DesignTokens.SPACE_M);

        trackerTable.pack();
        trackerTable.setPosition(w - trackerTable.getWidth() - DesignTokens.SPACE_M,
            infoPanel.getY() - trackerTable.getHeight() - 10);

        toolbar.pack();
        toolbar.setPosition(DesignTokens.SPACE_M, h - toolbar.getHeight() - DesignTokens.SPACE_M);

        // 状态栏须在工具栏/信息面板定位之后布局，才能据其宽度算出中间空档
        layoutStatusBar(w, h);

        // 玩家名称位置：下(你)/左/上(搭档)/右；顶部搭档下移，避免与顶部状态栏重叠
        playerNameLabels[0].setPosition(20, 132);
        playerNameLabels[1].setPosition(20, h / 2f);
        playerNameLabels[2].setPosition(w / 2f - 40, h - 96);
        playerNameLabels[3].setPosition(w - 150, h / 2f);

        layoutActionTable();
        refreshDynamic();
    }

    /**
     * 顶部状态栏布局：优先置于左上角工具栏与右上角信息面板之间的横向空档内，<strong>宽度取实际空档</strong>
     * （不再强制最小宽度，避免越界压住两侧控件——CodeRabbit）；空档过窄时整行下移到工具栏/信息面板下方。
     * 高度按换行后的文字实际高度，并限制在顶部区内（超出由容器裁剪），避免长文案换行覆盖玩家名牌/牌桌。
     */
    private void layoutStatusBar(float w, float h) {
        float top = h - DesignTokens.SPACE_S;
        float bandLeft = toolbar.getX() + toolbar.getWidth() + DesignTokens.SPACE_M;
        float bandRight = infoPanel.getX() - DesignTokens.SPACE_M;
        float gap = bandRight - bandLeft;
        if (gap >= STATUS_MIN_BAND_WIDTH) {
            statusLabel.setWidth(gap);
            // 高度上限：底部须停在顶部搭档名牌（约 h-96）之上，避免覆盖玩家区/牌区
            float maxH = Math.max(toolbar.getHeight(), top - (h - 96f) - DesignTokens.SPACE_S);
            float statusH = Math.min(statusLabel.getPrefHeight(), maxH);
            statusContainer.setBounds(bandLeft, top - statusH, gap, statusH);
        } else {
            // 空档过窄（极小窗）：整行下移到工具栏与信息面板（取更靠下者）下方，此处横向无遮挡、可安全向下换行
            float width = w - 2 * DesignTokens.SPACE_M;
            statusLabel.setWidth(width);
            float statusH = statusLabel.getPrefHeight();
            float cTop = Math.min(toolbar.getY(), infoPanel.getY()) - DesignTokens.SPACE_S;
            statusContainer.setBounds(DesignTokens.SPACE_M, cTop - statusH, width, statusH);
        }
        statusContainer.invalidate();
    }

    private void layoutActionTable() {
        actionTable.pack();
        actionTable.setPosition((viewW - actionTable.getWidth()) / 2f, 134);
    }

    private void refreshDynamic() {
        updateHumanHand();
        renderTrick(-1);
        renderCenter();
        updateInfoPanel();
        updatePlayersPanel();
        updateTrackerPanel();
    }

    // ======================== 对局初始化 ========================

    private void startGame() {
        players = new Player[]{
            new Player(0, "你", true),
            new Player(1, "小明", false),
            new Player(2, "搭档小红", false),
            new Player(3, "小刚", false)
        };
        cardTracker = new CardTracker();
        initAIStrategy();
        engine = new GameEngine(players);
        engine.setLiveBang(config.isLiveBang());
        startNewRound();
    }

    private void initAIStrategy() {
        aiStrategy = createStrategy(config.getAiLevel(), cardTracker);
    }

    /**
     * 按难度与给定记牌器创建一个 AI 策略并套用当前「激进」配置。
     * 既供主线程持有的 {@link #aiStrategy}（叫主/埋底），也供后台决策绑定<strong>记牌器快照</strong>，
     * 从而让后台线程只操作独享副本、与主线程共享状态完全隔离（PERF-01/AI-01）。
     */
    private AIStrategy createStrategy(AILevel level, CardTracker tracker) {
        AIStrategy strategy = switch (level) {
            case EASY -> new EasyAI();
            case MEDIUM -> new MediumAI(tracker);
            case HARD -> new HardAI(tracker);
        };
        strategy.setAggressive(config.isAggressive());
        return strategy;
    }

    private void restartCurrentRound() {
        Rank[] cur = engine.getTeamLevels();
        Rank l0 = cur[0];
        Rank l1 = cur[1];
        cardTracker.reset();
        initAIStrategy();
        engine = new GameEngine(players);
        engine.setLiveBang(config.isLiveBang());
        Rank[] nl = engine.getTeamLevels();
        nl[0] = l0;
        nl[1] = l1;
        startNewRound();
    }

    private void startNewRound() {
        // 作废可能仍在途的上一局 AI 决策：换局后其结果不应再落子（后台只操作快照，不会破坏本局状态）
        aiTurnToken++;
        cancelPendingAiTask();
        cardTracker.reset();
        selectedKittyCards.clear();
        originalKitty.clear();
        selectedPlayCards.clear();
        waitingForHumanPlay = false;
        waitingForKitty = false;
        waitingForTributeReturn = false;
        currentHighlightIdx = -1;

        engine.startNewRound();

        clearCenter();
        trickGroup.clearChildren();
        actionTable.clearChildren();
        primaryBtn = null;
        updateInfoPanel();
        updatePlayersPanel();

        animateDealing(this::beginTrumpDeclaration);
    }

    // ======================== 发牌 ========================

    private void animateDealing(Runnable onComplete) {
        setStatus("发牌中...");
        showCenterBanner("发牌中", Theme.STATUS);
        float interval = engine.isFirstRound() ? 0.16f : 0.08f;
        updateHumanHand(interval);
        int n = players[0].getHand().size();
        schedule(interval * n + 0.3f, () -> {
            updateHumanHand();
            onComplete.run();
        });
    }

    // ======================== 进贡 / 回贡 ========================

    private void handleTributeFlow(Runnable onComplete) {
        tributeMessages = new StringBuilder();
        tributeOnComplete = onComplete;
        pendingTributeGivers.clear();
        pendingTributeGiveCards.clear();
        tributeDisplayCards.clear();

        int total = engine.getPreviousTributeCount();
        List<int[]> gives = new ArrayList<>();
        List<Card> giveCards = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            int[] info = engine.findNextTributeGiverInfo();
            if (info == null) {
                break;
            }
            int giverIdx = info[0];
            int receiverIdx = info[1];
            Card tributeCard = engine.getTributeCard(giverIdx);
            if (tributeCard == null) {
                break;
            }
            engine.executeTributeGive(giverIdx, tributeCard, receiverIdx);
            gives.add(new int[]{giverIdx, receiverIdx});
            giveCards.add(tributeCard);
        }

        if (gives.isEmpty()) {
            finishTributeFlow();
            return;
        }

        tributeDisplayCards.addAll(giveCards);
        displayCenterCards("进贡", tributeDisplayCards, true);
        showCenterBanner("进贡回合", Theme.ACCENT);
        updateHumanHand();

        boolean humanReceives = gives.get(0)[1] == 0;
        if (humanReceives) {
            for (int[] g : gives) {
                pendingTributeGivers.add(g[0]);
            }
            pendingTributeGiveCards.addAll(giveCards);
            tributeReturnCount = gives.size();

            selectedPlayCards.clear();
            waitingForTributeReturn = true;
            updateHumanHand();

            StringBuilder giverInfo = new StringBuilder();
            for (int i = 0; i < gives.size(); i++) {
                if (giverInfo.length() > 0) {
                    giverInfo.append("、");
                }
                giverInfo.append(players[gives.get(i)[0]].getName())
                    .append(" 进贡 ").append(cardName(giveCards.get(i)));
            }
            setStatus(giverInfo + "，请选择 " + tributeReturnCount + " 张牌回贡");

            actionTable.clearChildren();
            primaryBtn = UiUtils.button("确认回贡", assets.getButtonStyle(), this::confirmTributeReturn);
            primaryBtn.setDisabled(true);
            actionTable.add(primaryBtn).width(140).height(46);
            layoutActionTable();
        } else {
            StringBuilder giverInfo = new StringBuilder();
            for (int i = 0; i < gives.size(); i++) {
                int giverIdx = gives.get(i)[0];
                int receiverIdx = gives.get(i)[1];
                Card tributeCard = giveCards.get(i);
                if (giverInfo.length() > 0) {
                    giverInfo.append("、");
                }
                giverInfo.append(players[giverIdx].getName()).append(" 进贡 ")
                    .append(cardName(tributeCard)).append(" 给 ").append(players[receiverIdx].getName());
                Card returnCard = engine.autoSelectReturnCard(receiverIdx);
                if (returnCard != null) {
                    engine.executeTributeReturn(receiverIdx, returnCard, giverIdx);
                    appendTributeMessage(giverIdx, tributeCard, receiverIdx, returnCard);
                }
            }
            updateHumanHand();
            setStatus(giverInfo.toString());
            // 进贡牌在牌桌中央停留片刻，便于玩家看清 AI 之间上贡/回贡了哪些牌，再继续后续流程
            schedule(TRIBUTE_DISPLAY_SECONDS, this::finishTributeFlow);
        }
    }

    private void appendTributeMessage(int giverIdx, Card tributeCard, int receiverIdx, Card returnCard) {
        if (tributeMessages.length() > 0) {
            tributeMessages.append("；");
        }
        tributeMessages.append(players[giverIdx].getName()).append(" 进贡 ")
            .append(cardName(tributeCard)).append("，")
            .append(players[receiverIdx].getName()).append(" 还 ")
            .append(cardName(returnCard));
    }

    private void handleTributeReturnCardClick(Card card) {
        if (!waitingForTributeReturn) {
            return;
        }
        if (selectedPlayCards.contains(card)) {
            selectedPlayCards.remove(card);
        } else if (selectedPlayCards.size() < tributeReturnCount) {
            selectedPlayCards.add(card);
        }
        updateHumanHand();
        if (primaryBtn != null) {
            primaryBtn.setDisabled(selectedPlayCards.size() != tributeReturnCount);
        }
    }

    private void confirmTributeReturn() {
        if (!waitingForTributeReturn || selectedPlayCards.size() != tributeReturnCount) {
            return;
        }
        List<Card> returnCards = new ArrayList<>(selectedPlayCards);
        waitingForTributeReturn = false;
        selectedPlayCards.clear();
        actionTable.clearChildren();
        primaryBtn = null;

        int returnCount = Math.min(returnCards.size(),
            Math.min(pendingTributeGivers.size(), pendingTributeGiveCards.size()));
        for (int i = 0; i < returnCount; i++) {
            int giverIdx = pendingTributeGivers.get(i);
            Card tributeCard = pendingTributeGiveCards.get(i);
            Card returnCard = returnCards.get(i);
            engine.executeTributeReturn(0, returnCard, giverIdx);
            appendTributeMessage(giverIdx, tributeCard, 0, returnCard);
        }
        updateHumanHand();
        finishTributeFlow();
    }

    private void finishTributeFlow() {
        engine.finishTribute();
        updateHumanHand();
        if (tributeMessages != null && tributeMessages.length() > 0) {
            setStatus("进贡：" + tributeMessages);
            if (!tributeDisplayCards.isEmpty()) {
                displayCenterCards("进贡", tributeDisplayCards, true);
            }
        }
        tributeOnComplete.run();
    }

    // ======================== 叫主 ========================

    private void afterTrumpDeclared(int dealerIdx) {
        // 记录埋底前最初发到的 6 张底牌，供"查看底牌"规则在出牌阶段展示给没干锅的玩家
        originalKitty.clear();
        if (engine.getKitty() != null) {
            originalKitty.addAll(engine.getKitty());
        }
        displayCenterCards("底牌", engine.getKitty(), true);
        TrumpInfo trumpInfo = engine.getTrumpInfo();
        if (trumpInfo != null && trumpInfo.getTrumpSuit() != null) {
            showCenterBanner("亮主 " + trumpInfo.getTrumpSuit().getDisplayName()
                + trumpInfo.getTrumpRank().getDisplayName(), Theme.ACCENT);
        }
        updateInfoPanel();
        updatePlayersPanel();
        if (engine.isTributeRequired()) {
            handleTributeFlow(() -> proceedToKittySelection(dealerIdx));
        } else {
            proceedToKittySelection(dealerIdx);
        }
    }

    private void proceedToKittySelection(int dealerIdx) {
        if (dealerIdx == 0) {
            beginKittySelection();
        } else {
            handleAIKitty(dealerIdx);
        }
    }

    private void beginTrumpDeclaration() {
        updateHumanHand();
        boolean isFirstRound = engine.isFirstRound();
        boolean humanHasBigJoker = engine.playerHasBigJoker(0);

        if (isFirstRound && !humanHasBigJoker) {
            setStatus("第一局需要亮大王定庄，你没有大王，电脑正在考虑...");
            actionTable.clearChildren();
            humanPassTrump();
            return;
        }

        if (isFirstRound) {
            Rank level = engine.getTeamLevels()[players[0].getTeam()];
            Map<Suit, Integer> levelCounts = new EnumMap<>(Suit.class);
            for (Card card : players[0].getHand()) {
                if (card.getRank() == level && card.getSuit() != null) {
                    levelCounts.merge(card.getSuit(), 1, Integer::sum);
                }
            }
            boolean anyLevelSuit = levelCounts.values().stream().anyMatch(c -> c >= 1);
            actionTable.clearChildren();
            if (anyLevelSuit) {
                // 叫某花色作主，须持有该花色的级牌（如打3要梅花须有梅花3）——按用户诉求，
                // 不能凭空指定花色。各花色持有的级牌张数一并展示，便于理解"张数越多越硬"。
                setStatus("第一局：你有大王可定庄；想叫哪门作主牌，须持有该门的 "
                    + level.getDisplayName() + "（括号内为你持有的张数），或选择不叫");
                for (Suit suit : Suit.values()) {
                    int count = levelCounts.getOrDefault(suit, 0);
                    final Suit s = suit;
                    TextButton btn = new TextButton("叫" + suit.getDisplayName()
                        + "（" + count + "张" + level.getDisplayName() + "）", assets.getDangerButtonStyle());
                    UiUtils.onClick(btn, () -> {
                        if (btn.isDisabled()) {
                            return;
                        }
                        actionTable.clearChildren();
                        engine.declareTrump(0, s);
                        setStatus("你亮王定庄，主牌：" + s.getDisplayName());
                        updateInfoPanel();
                        updateHumanHand();
                        afterTrumpDeclared(engine.getDealerIndex());
                    });
                    btn.setDisabled(count < 1);
                    actionTable.add(btn).width(150).height(44).padRight(6);
                }
            } else {
                // 有大王但无任何级牌：亮王定庄、随机定花色（兜底，符合规则文档"首局亮王"）
                setStatus("第一局：你有大王但无 " + level.getDisplayName()
                    + " 级牌，可亮王定庄（随机花色）或不叫");
                actionTable.add(UiUtils.button("亮王定庄（随机花色）",
                    assets.getDangerButtonStyle(), () -> {
                        actionTable.clearChildren();
                        Suit randomSuit = engine.declareTrumpRandomSuit(0);
                        setStatus("你亮王定庄，主牌：" + randomSuit.getDisplayName());
                        updateInfoPanel();
                        updateHumanHand();
                        afterTrumpDeclared(engine.getDealerIndex());
                    })).width(190).height(44).padRight(6);
            }
            actionTable.add(UiUtils.button("不叫", assets.getButtonStyle(), this::humanPassTrump))
                .width(90).height(44);
            layoutActionTable();
            return;
        }

        // 非首局：庄家由上一局结果确定（赢方互换 / 反庄为上局庄家的下家），不进行竞争抢庄。
        // 仅由该指定庄家确定主牌花色，避免叫主竞争覆盖确定性的庄家轮转。
        int designatedDealer = engine.getNextDealerIndex();
        if (designatedDealer < 0) {
            designatedDealer = engine.getDealerIndex() >= 0 ? engine.getDealerIndex() : 0;
        }
        if (designatedDealer == 0) {
            beginHumanDealerDeclaration();
        } else {
            beginAiDealerDeclaration(designatedDealer);
        }
    }

    /**
     * 非首局人类为庄家：从自己持有 ≥{@link #NON_FIRST_TRUMP_MIN} 张同花色当前级牌的花色中
     * 选择主牌花色；若没有满足张数的花色，则由底牌确定主牌（庄家不变）。
     */
    private void beginHumanDealerDeclaration() {
        Rank humanTrumpRank = engine.getTeamLevels()[players[0].getTeam()];
        Map<Suit, Integer> suitCounts = new EnumMap<>(Suit.class);
        for (Card card : players[0].getHand()) {
            if (card.getRank() == humanTrumpRank && card.getSuit() != null) {
                suitCounts.merge(card.getSuit(), 1, Integer::sum);
            }
        }
        boolean humanCanDeclare = suitCounts.values().stream()
            .anyMatch(c -> c >= NON_FIRST_TRUMP_MIN);

        if (!humanCanDeclare) {
            setStatus("你是本局庄家，但没有 " + NON_FIRST_TRUMP_MIN + " 张同花色级牌，由底牌确定主牌...");
            actionTable.clearChildren();
            declareTrumpFromKittyForDealer(0);
            return;
        }

        setStatus("你是本局庄家，请选择主牌花色（需 " + NON_FIRST_TRUMP_MIN + " 张同花色"
            + humanTrumpRank.getDisplayName() + "），或由底牌确定主牌");
        actionTable.clearChildren();
        for (Suit suit : Suit.values()) {
            int count = suitCounts.getOrDefault(suit, 0);
            final Suit s = suit;
            TextButton btn = new TextButton("叫" + suit.getDisplayName(), assets.getButtonStyle());
            UiUtils.onClick(btn, () -> {
                if (btn.isDisabled()) {
                    return;
                }
                actionTable.clearChildren();
                engine.declareTrump(0, s);
                setStatus("你定主：" + s.getDisplayName());
                updateInfoPanel();
                updateHumanHand();
                afterTrumpDeclared(0);
            });
            btn.setDisabled(count < NON_FIRST_TRUMP_MIN);
            actionTable.add(btn).width(110).height(44).padRight(6);
        }
        actionTable.add(UiUtils.button("由底牌定主", assets.getButtonStyle(), () -> {
            actionTable.clearChildren();
            declareTrumpFromKittyForDealer(0);
        })).width(120).height(44);
        layoutActionTable();
    }

    /**
     * 非首局 AI 为庄家：AI 从持有 ≥{@link #NON_FIRST_TRUMP_MIN} 张同花色级牌的花色中确定主牌花色，
     * 若没有满足张数的花色则由底牌确定主牌。庄家固定为传入的指定庄家，不被其他玩家抢走。
     */
    private void beginAiDealerDeclaration(int dealerIdx) {
        setStatus(players[dealerIdx].getName() + " 是本局庄家，正在确定主牌...");
        actionTable.clearChildren();
        schedule(AI_BIDDING_DELAY, () -> {
            Player ai = players[dealerIdx];
            Rank rank = engine.getTeamLevels()[ai.getTeam()];
            Suit chosenSuit = aiStrategy.chooseTrumpSuit(ai, rank, NON_FIRST_TRUMP_MIN);
            if (chosenSuit != null) {
                engine.declareTrump(dealerIdx, chosenSuit);
                setStatus(ai.getName() + " 定主：" + chosenSuit.getDisplayName());
                updateInfoPanel();
                updateHumanHand();
                afterTrumpDeclared(dealerIdx);
            } else {
                declareTrumpFromKittyForDealer(dealerIdx);
            }
        });
    }

    private void humanPassTrump() {
        actionTable.clearChildren();
        setStatus("你选择了不叫，电脑正在考虑...");
        boolean[] declared = {false};

        for (int i = 1; i <= 3; i++) {
            final int idx = i;
            schedule(0.5f * i, () -> {
                if (declared[0]) {
                    return;
                }
                Player p = players[idx];
                if (!engine.playerHasBigJoker(idx)) {
                    setStatus(p.getName() + " 没有大王，不叫");
                    return;
                }
                declared[0] = true;
                // 首局 AI 亮王后，由 AI 根据自己的牌选择主牌花色（不再随机指定）
                Suit chosenSuit = firstRoundAiTrumpSuit(p);
                engine.declareTrump(idx, chosenSuit);
                setStatus(p.getName() + " 亮王定庄，主牌："
                    + chosenSuit.getDisplayName());
                updateInfoPanel();
                updateHumanHand();
                afterTrumpDeclared(idx);
            });
        }

        schedule(2.0f, () -> {
            if (!declared[0]) {
                declareTrumpFromKittyWithDelay();
            }
        });
    }

    /**
     * 首局 AI 亮王后，由 AI 根据自己手牌选择主牌花色：<strong>只叫自己持有级牌的花色</strong>
     * （如打3只叫自己有 3 的那门；按用户诉求，叫某花色须持该花色级牌），级牌越多越优先、同数取手牌最长者；
     * 若一张级牌都没有，则亮王随机定花色兜底（符合规则文档"首局亮王"）。
     */
    private Suit firstRoundAiTrumpSuit(Player ai) {
        Rank level = engine.getTeamLevels()[ai.getTeam()];
        Map<Suit, Integer> levelCounts = new EnumMap<>(Suit.class);
        Map<Suit, Integer> suitCounts = new EnumMap<>(Suit.class);
        for (Card c : ai.getHand()) {
            if (c.getSuit() == null) {
                continue;
            }
            suitCounts.merge(c.getSuit(), 1, Integer::sum);
            if (c.getRank() == level) {
                levelCounts.merge(c.getSuit(), 1, Integer::sum);
            }
        }
        Suit best = null;
        int bestLevel = 0;
        int bestTotal = -1;
        for (Map.Entry<Suit, Integer> e : levelCounts.entrySet()) {
            int lv = e.getValue();
            int total = suitCounts.getOrDefault(e.getKey(), 0);
            if (lv > bestLevel || (lv == bestLevel && total > bestTotal)) {
                bestLevel = lv;
                bestTotal = total;
                best = e.getKey();
            }
        }
        if (best != null) {
            return best;
        }
        // 无任何级牌：随机定花色兜底
        Suit[] suits = Suit.values();
        return suits[java.util.concurrent.ThreadLocalRandom.current().nextInt(suits.length)];
    }

    private void declareTrumpFromKittyWithDelay() {
        setStatus("无人叫牌，从底牌确定主牌花色...");
        schedule(1.0f, () -> {
            int newDealer = engine.declareTrumpFromKitty();
            TrumpInfo ti = engine.getTrumpInfo();
            setStatus("底牌确定主牌：" + ti.getTrumpSuit().getDisplayName()
                + "，庄家：" + players[newDealer].getName());
            updateInfoPanel();
            updateHumanHand();
            afterTrumpDeclared(newDealer);
        });
    }

    private void declareTrumpFromKittyForDealer(int dealerIdx) {
        setStatus("庄家无法叫主，从底牌确定主牌花色...");
        actionTable.clearChildren();
        schedule(1.0f, () -> {
            int newDealer = engine.declareTrumpFromKittyForDealer(dealerIdx);
            TrumpInfo ti = engine.getTrumpInfo();
            setStatus("底牌确定主牌：" + ti.getTrumpSuit().getDisplayName()
                + "，庄家：" + players[newDealer].getName());
            updateInfoPanel();
            updateHumanHand();
            afterTrumpDeclared(newDealer);
        });
    }

    // ======================== 埋底 / 扣王 ========================

    private void beginKittySelection() {
        waitingForKitty = true;
        selectedKittyCards.clear();
        setStatus("请选择6张牌作为底牌（已选：0/6）（扣王：大王=2血，小王=1血）");

        actionTable.clearChildren();
        primaryBtn = UiUtils.button("确认", assets.getButtonStyle(), this::confirmKitty);
        primaryBtn.setDisabled(true);
        actionTable.add(primaryBtn).width(130).height(46);
        layoutActionTable();

        updateHumanHand();
    }

    private void toggleKittyCard(Card card) {
        if (selectedKittyCards.contains(card)) {
            selectedKittyCards.remove(card);
        } else if (selectedKittyCards.size() < 6) {
            selectedKittyCards.add(card);
        }
        setStatus("请选择6张牌作为底牌（已选：" + selectedKittyCards.size()
            + "/6）（扣王：大王=2血，小王=1血）");
        if (primaryBtn != null) {
            primaryBtn.setDisabled(selectedKittyCards.size() != 6);
        }
        updateHumanHand();
    }

    private void confirmKitty() {
        if (!waitingForKitty || selectedKittyCards.size() != 6) {
            return;
        }
        waitingForKitty = false;
        actionTable.clearChildren();
        primaryBtn = null;
        engine.setKitty(new ArrayList<>(selectedKittyCards));
        selectedKittyCards.clear();
        setStatus("底牌已确认，游戏开始！");
        updateHumanHand();
        updateInfoPanel();
        displayBuriedKitty();
        schedule(0.5f, this::processCurrentPlayer);
    }

    private void handleAIKitty(int dealerIndex) {
        schedule(0.8f, () -> {
            Player dealer = players[dealerIndex];
            List<Card> kittyCards = aiStrategy.chooseKittyCards(dealer, engine.getKitty(), engine.getTrumpInfo());
            engine.setKitty(kittyCards);
            updateHumanHand();
            displayBuriedKitty();
            setStatus("游戏开始！");
            schedule(0.5f, this::processCurrentPlayer);
        });
    }

    // ======================== 出牌 ========================

    private void processCurrentPlayer() {
        if (engine.getPhase() != GamePhase.PLAYING) {
            return;
        }
        int currentIdx = engine.getCurrentPlayerIndex();
        Player currentPlayer = players[currentIdx];
        currentHighlightIdx = currentIdx;
        updatePlayersPanel();

        if (currentPlayer.isHuman()) {
            waitingForHumanPlay = true;
            selectedPlayCards.clear();
            showPlayButton();
            updateHumanHand();
            setStatus("轮到你出牌（选中牌后点击出牌按钮或右击出牌）");
        } else {
            waitingForHumanPlay = false;
            updateHumanHand();
            setStatus(currentPlayer.getName() + " 思考中...");
            // 保留 0.5s 停顿用于节奏感；停顿结束后把 AI 决策提交到后台线程，避免阻塞渲染线程。
            final int idx = currentIdx;
            final int token = ++aiTurnToken;
            schedule(0.5f, () -> submitAiTurn(idx, token));
        }
    }

    /**
     * 在后台线程计算 AI 出牌并回主线程落子（PERF-01/AI-01）。
     * <p>
     * 关键点：在<strong>主线程</strong>对引擎与记牌器各做一次一致性快照，后台线程只在这些
     * 独享副本上决策 → 与主线程共享状态（{@link #engine}/{@link #cardTracker}/手牌）无任何数据竞争，
     * 即便此刻玩家点「重开本局」触发 {@code reset} 也不会影响后台计算；最终以 {@link #aiTurnToken}
     * 作废过期结果。返回的牌与真实手牌是同一批不可变 {@link Card}（{@code copy} 共享牌引用），
     * 故可直接在真实引擎上校验并出牌。
     * <p>
     * 兜底（空/异常）决策同样在后台线程计算，渲染线程只负责最终落子；结果经
     * {@link Gdx#app} 回主线程后再挂到<strong>牌桌 Stage 的 Action 队列</strong>，
     * 从而仅当牌桌重新可见（{@code render} 驱动 {@code stage.act}）时才真正落子——
     * 避免在规则页隐藏牌桌期间提交出牌、丢失出牌动画。
     */
    private void submitAiTurn(int playerIndex, int token) {
        if (!isAiTurnStillValid(playerIndex, token)) {
            return;
        }
        final GameEngine snapshot = engine.copy();
        final CardTracker trackerSnapshot = cardTracker.copy();
        // 在 UI 线程一次性读取「激进」配置并下传，避免后台工作线程读取共享的 AppConfig（线程安全）。
        final boolean aggressive = config.isAggressive();
        final AIStrategy worker = createStrategy(config.getAiLevel(), trackerSnapshot);
        // 取消可能仍在队列/运行的上一次在途任务，避免新回合排在过时搜索之后
        cancelPendingAiTask();
        aiTaskFuture = aiExecutor.submit(() -> {
            List<Card> cards = chooseCardsWithFallback(worker, snapshot, playerIndex, aggressive);
            if (disposed || Thread.currentThread().isInterrupted()) {
                return;
            }
            Gdx.app.postRunnable(() -> {
                if (disposed) {
                    return;
                }
                stage.addAction(Actions.run(() -> applyAiTurn(playerIndex, token, cards, aggressive)));
            });
        });
    }

    /**
     * 后台线程计算 AI 出牌：优先用配置策略，异常/空结果时记录日志并在<strong>同一后台线程</strong>
     * 用轻量 {@link EasyAI} 兜底，保证渲染线程不做重计算、且本回合总能产出一手牌。
     */
    private List<Card> chooseCardsWithFallback(AIStrategy worker, GameEngine snapshot,
                                               int playerIndex, boolean aggressive) {
        Player snapshotPlayer = snapshot.getPlayers()[playerIndex];
        try {
            List<Card> cards = worker.chooseCards(snapshotPlayer, snapshot);
            if (cards != null && !cards.isEmpty()) {
                return cards;
            }
            log.warn("AI 策略返回空决策，改用兜底策略（玩家 {}）", playerIndex);
        } catch (RuntimeException e) {
            log.error("AI 策略决策异常，改用兜底策略（玩家 {}）", playerIndex, e);
        }
        return fallbackStrategy(aggressive).chooseCards(snapshotPlayer, snapshot);
    }

    /** 兜底轻量策略：统一用下传的「激进」配置构造 {@link EasyAI}，供后台/主线程两处兜底一致复用。 */
    private EasyAI fallbackStrategy(boolean aggressive) {
        EasyAI easy = new EasyAI();
        easy.setAggressive(aggressive);
        return easy;
    }

    /** 在主线程落子：再次校验在途结果仍然有效，必要时用轻量策略兜底，保证对局继续。 */
    private void applyAiTurn(int playerIndex, int token, List<Card> cards, boolean aggressive) {
        if (!isAiTurnStillValid(playerIndex, token)) {
            return;
        }
        aiTaskFuture = null;
        if (cards == null || cards.isEmpty() || !engine.isValidPlay(playerIndex, cards)) {
            // 理论上不可达（token 守卫确保引擎状态未变、后台已保证非空）：作为最后防线保证回合必然推进
            log.warn("AI 决策在真实引擎上无效，主线程兜底（玩家 {}）", playerIndex);
            cards = fallbackStrategy(aggressive).chooseCards(players[playerIndex], engine);
        }
        executePlayMulti(playerIndex, cards);
    }

    /** 取消在途 AI 决策任务：移除未开始的排队任务并中断正在运行的搜索（HardAI 会据中断标志尽快退出）。 */
    private void cancelPendingAiTask() {
        if (aiTaskFuture != null) {
            aiTaskFuture.cancel(true);
            aiTaskFuture = null;
        }
    }

    /** 当前仍停留在该 AI 玩家的出牌决策、且未换局/未销毁时，这次 AI 请求才有效。 */
    private boolean isAiTurnStillValid(int playerIndex, int token) {
        return !disposed
            && token == aiTurnToken
            && engine.getPhase() == GamePhase.PLAYING
            && engine.getCurrentPlayerIndex() == playerIndex;
    }

    private void handleHumanCardClick(Card card) {
        if (!waitingForHumanPlay) {
            return;
        }
        if (selectedPlayCards.contains(card)) {
            selectedPlayCards.remove(card);
        } else {
            selectedPlayCards.add(card);
        }
        updateHumanHand();
        updatePlayButtonState();
    }

    private void showPlayButton() {
        actionTable.clearChildren();
        primaryBtn = UiUtils.button("出牌", assets.getButtonStyle(), this::confirmPlay);
        primaryBtn.setDisabled(true);
        actionTable.add(primaryBtn).width(130).height(46);
        layoutActionTable();
    }

    private void updatePlayButtonState() {
        if (primaryBtn == null) {
            return;
        }
        boolean valid = !selectedPlayCards.isEmpty() && engine.isValidPlay(0, selectedPlayCards);
        primaryBtn.setDisabled(!valid);
    }

    private void confirmPlay() {
        if (!waitingForHumanPlay || selectedPlayCards.isEmpty()) {
            return;
        }
        if (!engine.isValidPlay(0, selectedPlayCards)) {
            return;
        }
        waitingForHumanPlay = false;
        actionTable.clearChildren();
        primaryBtn = null;
        List<Card> cardsToPlay = new ArrayList<>(selectedPlayCards);
        selectedPlayCards.clear();
        executePlayMulti(0, cardsToPlay);
    }

    private void executePlayMulti(int playerIndex, List<Card> cards) {
        if (engine.getTrickCardsPlayed() > 0) {
            Card leadCard = engine.getCurrentTrick()[engine.getCurrentTrickLeader()];
            Suit leadSuit = engine.getTrumpInfo().getEffectiveSuit(leadCard);
            for (Card card : cards) {
                Suit cardSuit = engine.getTrumpInfo().getEffectiveSuit(card);
                if (leadSuit != null && leadSuit != cardSuit) {
                    cardTracker.markVoidSuit(playerIndex, leadSuit);
                    break;
                }
            }
        }

        engine.playCards(playerIndex, cards);
        for (Card card : cards) {
            cardTracker.cardPlayed(card, playerIndex);
        }

        renderTrick(playerIndex);
        updateHumanHand();
        updateTrackerPanel();

        if (engine.getTrickCardsPlayed() == 4) {
            schedule(1.0f, this::completeTrick);
        } else {
            processCurrentPlayer();
        }
    }

    private void completeTrick() {
        int winner = engine.evaluateTrick();
        updateInfoPanel();
        updateTrackerPanel();

        if (engine.isRoundOver()) {
            showRoundResult();
        } else {
            setStatus(players[winner].getName() + " 赢得此墩");
            schedule(0.3f, () -> animateTrickCollection(() -> schedule(0.2f, this::processCurrentPlayer)));
        }
    }

    // ======================== 结算 ========================

    private void showRoundResult() {
        RoundResult result = engine.calculateRoundResult();
        clearTrick();

        String winner = (result.getWinningTeam() == players[0].getTeam()) ? "你的队伍" : "对方队伍";
        String resultText = winner + "获胜！升 " + result.getLevelChange() + " 级";

        boolean gameWon = false;
        if (result.getWinningTeam() >= 0 && result.getLevelChange() > 0) {
            Rank[] levels = engine.getTeamLevels();
            int team = result.getWinningTeam();
            int newVal = levels[team].getValue() + result.getLevelChange();
            if (newVal > Rank.TEN.getValue()) {
                gameWon = true;
                levels[team] = Rank.TEN;
            } else {
                for (Rank r : Rank.values()) {
                    if (r.getValue() == newVal && r != Rank.SMALL_JOKER && r != Rank.BIG_JOKER) {
                        levels[team] = r;
                        break;
                    }
                }
            }
        }

        StringBuilder statusMsg = new StringBuilder();
        if (gameWon) {
            String gameWinner = (result.getWinningTeam() == players[0].getTeam()) ? "你的队伍" : "对方队伍";
            statusMsg.append("游戏结束！").append(gameWinner).append("打碎10获胜！");
        } else {
            statusMsg.append("本局结束！").append(resultText);
        }
        statusMsg.append(" 防守方得分：").append(result.getDefenderPoints());
        if (result.getKittyBloods() > 0) {
            statusMsg.append(" 扣王血：").append(result.getKittyBloods());
        }
        if (result.getTributeCount() > 0) {
            statusMsg.append(" 下轮进贡：").append(result.getTributeCount()).append("个");
        }
        setStatus(statusMsg.toString());

        actionTable.clearChildren();
        primaryBtn = null;
        boolean finalGameWon = gameWon;
        actionTable.add(UiUtils.button(gameWon ? "新游戏" : "下一局", assets.getButtonStyle(), () -> {
            actionTable.clearChildren();
            if (finalGameWon) {
                Rank[] lvls = engine.getTeamLevels();
                lvls[0] = Rank.THREE;
                lvls[1] = Rank.THREE;
            }
            startNewRound();
        })).width(140).height(48).padRight(8);
        actionTable.add(UiUtils.button("显示底牌", assets.getButtonStyle(), this::showKittyCards))
            .width(120).height(48);
        layoutActionTable();

        updateInfoPanel();
        updatePlayersPanel();
    }

    /**
     * 按大连打滚子规则查看底牌（工具栏"看底牌"）：
     * <ul>
     *   <li>叫主/埋底前：展示最初发到的底牌；</li>
     *   <li>出牌中：干锅（人类是本局庄家）或本局扣王，可看扣好的底牌；否则只能看最初发的底牌，
     *       扣下的底牌要到本局结束才可见；</li>
     *   <li>本局结束：可看扣好的底牌。</li>
     * </ul>
     */
    private void viewKittyByRule() {
        if (engine.getTrumpInfo() == null
            || engine.getKitty() == null || engine.getKitty().isEmpty()) {
            setStatus("底牌尚未产生");
            return;
        }
        GamePhase phase = engine.getPhase();
        boolean buried = phase == GamePhase.PLAYING || phase == GamePhase.ROUND_END;
        boolean humanIsDealer = engine.getDealerIndex() == 0;   // 干锅：人类是本局庄家
        boolean kouWang = engine.getKittyBloods() > 0;          // 本局是否扣王
        boolean roundOver = phase == GamePhase.ROUND_END;
        boolean canSeeBuried = humanIsDealer || kouWang || roundOver;

        List<Card> show;
        String title;
        boolean buriedHidden = false;
        if (!buried) {
            // 埋底尚未完成：底牌即为最初发的底牌
            show = engine.getKitty();
            title = "最初底牌";
        } else if (canSeeBuried) {
            show = engine.getKitty();
            title = kouWang ? "扣王底牌" : "底牌";
        } else {
            // 没干锅没扣王且本局未结束：只能看最初发的底牌，看不到扣下的底牌
            if (originalKitty.isEmpty()) {
                setStatus("当前无法查看扣下的底牌，本局结束后可查看");
                return;
            }
            show = new ArrayList<>(originalKitty);
            title = "最初底牌";
            buriedHidden = true;
        }

        displayCenterCards(title, show, true);
        int pts = 0;
        StringBuilder sb = new StringBuilder(title).append("：");
        for (Card card : show) {
            sb.append(cardName(card)).append(" ");
            pts += card.getPoints();
        }
        sb.append("（分值：").append(pts).append("分）");
        if (buriedHidden) {
            sb.append("  ·扣下的底牌本局结束后可见");
        }
        setStatus(sb.toString());
    }

    private void showKittyCards() {
        List<Card> kittyCards = engine.getKitty();
        if (kittyCards == null || kittyCards.isEmpty()) {
            setStatus("底牌信息不可用");
            return;
        }
        displayCenterCards("底牌", kittyCards, true);
        int kittyPoints = 0;
        StringBuilder kittyText = new StringBuilder("底牌：");
        for (Card card : kittyCards) {
            kittyText.append(cardName(card)).append(" ");
            kittyPoints += card.getPoints();
        }
        kittyText.append("（分值：").append(kittyPoints).append("分）");
        setStatus(kittyText.toString());
    }

    // ======================== 渲染：手牌 ========================

    private void updateHumanHand() {
        updateHumanHand(-1f);
    }

    private void updateHumanHand(float dealInterval) {
        handGroup.clearChildren();
        List<Card> hand = sortForDisplay(players[0].getHand(), engine.getTrumpInfo());
        int n = hand.size();
        if (n == 0) {
            return;
        }
        float avail = viewW - 40f;
        float step = n > 1 ? Math.min(OVERLAP, (avail - CARD_W) / (n - 1)) : OVERLAP;
        float rowW = (n - 1) * step + CARD_W;
        float startX = (viewW - rowW) / 2f;
        float baseY = 14f;

        for (int i = 0; i < n; i++) {
            final Card c = hand.get(i);
            CardActor ca = new CardActor(assets, c, true);
            boolean selected = (waitingForKitty && selectedKittyCards.contains(c))
                || ((waitingForHumanPlay || waitingForTributeReturn) && selectedPlayCards.contains(c));
            ca.setSelected(selected);
            ca.setPosition(startX + i * step, baseY + (selected ? 20f : 0f));

            ClickListener cl = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    onHandCardClicked(c, event.getButton());
                }
            };
            cl.setButton(-1);
            ca.addListener(cl);

            if (dealInterval > 0) {
                ca.getColor().a = 0f;
                ca.addAction(Actions.sequence(Actions.delay(dealInterval * i), Actions.fadeIn(0.2f)));
            }
            handGroup.addActor(ca);
        }
    }

    private void onHandCardClicked(Card card, int button) {
        if (waitingForTributeReturn) {
            handleTributeReturnCardClick(card);
            return;
        }
        if (waitingForHumanPlay) {
            if (button == Input.Buttons.RIGHT) {
                if (!selectedPlayCards.contains(card)) {
                    selectedPlayCards.add(card);
                }
                if (engine.isValidPlay(0, selectedPlayCards)) {
                    confirmPlay();
                } else {
                    updateHumanHand();
                    updatePlayButtonState();
                }
            } else {
                handleHumanCardClick(card);
            }
            return;
        }
        if (waitingForKitty) {
            toggleKittyCard(card);
        }
    }

    // ======================== 渲染：出牌区 ========================

    private void renderTrick(int animateIdx) {
        trickGroup.clearChildren();
        List<Card>[] trick = engine.getCurrentTrickCards();
        boolean anyPlayed = false;
        for (List<Card> played : trick) {
            if (played != null && !played.isEmpty()) {
                anyPlayed = true;
                break;
            }
        }
        if (anyPlayed) {
            clearCenter();
        }
        float cx = viewW / 2f;
        float cy = viewH / 2f + 10f;
        float[][] anchors = {
            {cx, cy - 120f},
            {cx - 170f, cy},
            {cx, cy + 80f},
            {cx + 170f, cy}
        };
        // 当前墩暂时"牌最大"的那家（-1 表示本墩尚无人出牌）：用于在其出牌组右下角叠加醒目角标
        int winner = engine.getCurrentTrickWinner();
        float winnerRight = 0f;
        float winnerBottom = 0f;
        boolean winnerFound = false;
        for (int i = 0; i < 4; i++) {
            List<Card> cards = trick[i];
            if (cards == null || cards.isEmpty()) {
                continue;
            }
            float advance = CARD_W - 20f;
            float groupW = (cards.size() - 1) * advance + CARD_W;
            float startX = anchors[i][0] - groupW / 2f;
            float yy = anchors[i][1] - CARD_H / 2f;
            for (int j = 0; j < cards.size(); j++) {
                CardActor ca = new CardActor(assets, cards.get(j), true);
                float tx = startX + j * advance;
                ca.setPosition(tx, yy);
                if (i == animateIdx) {
                    float dx = 0;
                    float dy = 0;
                    switch (i) {
                        case 0 -> dy = 60f;
                        case 1 -> dx = -60f;
                        case 2 -> dy = -60f;
                        case 3 -> dx = 60f;
                        default -> { }
                    }
                    ca.setPosition(tx + dx, yy + dy);
                    ca.getColor().a = 0f;
                    ca.addAction(Actions.parallel(Actions.moveTo(tx, yy, 0.25f), Actions.fadeIn(0.25f)));
                }
                trickGroup.addActor(ca);
            }
            if (i == winner) {
                winnerRight = startX + groupW;
                winnerBottom = yy;
                winnerFound = true;
            }
        }
        if (winnerFound) {
            addTrickWinnerBadge(winnerRight, winnerBottom);
        }
    }

    /**
     * 在当前墩「牌最大」的那家出牌组右下角叠加一个醒目的金色「最大」角标，便于单机玩家一眼看出
     * 此刻哪家的牌暂时领先（issue #219）。判定由引擎 {@link GameEngine#getCurrentTrickWinner()}
     * 给出，口径与最终赢墩完全一致。
     */
    private void addTrickWinnerBadge(float groupRight, float groupBottom) {
        Table badge = new Table();
        badge.setBackground(assets.drawable(DesignTokens.GOLD));
        Label lbl = new Label("最大", assets.getLabelStyle());
        lbl.setColor(DesignTokens.TRICK_WINNER_TEXT);
        badge.add(lbl).pad(DesignTokens.SPACE_XS, DesignTokens.SPACE_S,
            DesignTokens.SPACE_XS, DesignTokens.SPACE_S);
        badge.pack();
        // 贴在出牌组右下角并略向外探出，突出于牌面之上
        badge.setPosition(groupRight - badge.getWidth() / 2f, groupBottom - badge.getHeight() / 2f);
        trickGroup.addActor(badge);
    }

    private void clearTrick() {
        trickGroup.clearChildren();
    }

    private void animateTrickCollection(Runnable onComplete) {
        if (trickGroup.getChildren().size == 0) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        trickGroup.addAction(Actions.sequence(Actions.fadeOut(0.3f), Actions.run(() -> {
            trickGroup.clearChildren();
            trickGroup.getColor().a = 1f;
            if (onComplete != null) {
                onComplete.run();
            }
        })));
    }

    // ======================== 渲染：中央底牌 / 进贡 ========================

    private void displayCenterCards(String title, List<Card> cards, boolean faceUp) {
        centerTitle = title;
        centerCards = cards == null ? null : new ArrayList<>(cards);
        centerFaceUp = faceUp;
        renderCenter();
    }

    private void clearCenter() {
        centerTitle = null;
        centerCards = null;
        centerGroup.clearChildren();
    }

    private void renderCenter() {
        centerGroup.clearChildren();
        if (centerCards == null || centerCards.isEmpty()) {
            return;
        }
        float cx = viewW / 2f;
        float cy = viewH / 2f + 10f;

        Label title = new Label(centerTitle, assets.getLabelStyleSmall());
        title.setColor(Theme.STATUS);
        title.pack();
        title.setPosition(cx - title.getWidth() / 2f, cy + CARD_H / 2f + 6f);
        centerGroup.addActor(title);

        float advance = 20f;
        float groupW = (centerCards.size() - 1) * advance + CARD_W;
        float startX = cx - groupW / 2f;
        float yy = cy - CARD_H / 2f;
        for (int i = 0; i < centerCards.size(); i++) {
            CardActor ca = new CardActor(assets, centerCards.get(i), centerFaceUp);
            ca.setPosition(startX + i * advance, yy);
            centerGroup.addActor(ca);
        }
    }

    private void displayBuriedKitty() {
        if (engine.getKittyBloods() > 0) {
            displayCenterCards("扣王", engine.getKitty(), true);
            showCenterBanner("扣王！+" + engine.getKittyBloods() + " 血", Theme.ACCENT);
        } else {
            displayCenterCards("底牌", engine.getKitty(), false);
            showCenterBanner("埋底完成", Theme.STATUS);
        }
    }

    /**
     * 在牌桌中央弹出一条带缩放+淡入淡出动画的提示横幅，用于发牌/亮主/扣牌等阶段的视觉强化。
     * 横幅作为一次性覆盖层加入舞台顶层，动画结束后自动移除，不影响中央底牌/出牌区的渲染。
     */
    private void showCenterBanner(String text, Color color) {
        if (viewW <= 0 || viewH <= 0) {
            return;
        }
        Label banner = new Label(text, assets.getTitleStyle());
        banner.setColor(color);
        banner.pack();
        banner.setOrigin(Align.center);
        banner.setPosition((viewW - banner.getWidth()) / 2f, viewH / 2f + CARD_H + 20f);
        banner.getColor().a = 0f;
        banner.setScale(0.6f);
        banner.addAction(Actions.sequence(
            Actions.parallel(Actions.fadeIn(0.25f), Actions.scaleTo(1.15f, 1.15f, 0.25f)),
            Actions.scaleTo(1f, 1f, 0.12f),
            Actions.delay(1.0f),
            Actions.parallel(Actions.fadeOut(0.3f), Actions.moveBy(0f, 24f, 0.3f)),
            Actions.removeActor()));
        stage.addActor(banner);
    }

    // ======================== 渲染：信息面板 / 玩家 / 记牌器 ========================

    private void updateInfoPanel() {
        roundLabel.setText("第 " + engine.getRoundNumber() + " 局");

        TrumpInfo ti = engine.getTrumpInfo();
        if (ti != null) {
            String suitName = ti.getTrumpSuit() != null
                ? ti.getTrumpSuit().getDisplayName() : "无";
            trumpLabel.setText("主牌：" + suitName + " " + ti.getTrumpRank().getDisplayName());
        } else {
            trumpLabel.setText("主牌：未定");
        }

        scoreLabel.setText("防守方得分：" + engine.getDefenderPoints());

        int tributeCount = engine.getPreviousTributeCount();
        if (engine.isTributeRequired() && tributeCount > 0) {
            tributeLabel.setText("本局进贡：" + tributeCount + " 个（上贡给庄家）");
            tributeLabel.setColor(Assets.GOLD);
        } else {
            tributeLabel.setText("本局进贡：无");
            tributeLabel.setColor(Color.WHITE);
        }

        if (ti != null) {
            dealerLabel.setText("庄家：" + players[engine.getDealerIndex()].getName());
            dealerLabel.setColor(Assets.GOLD);
        } else {
            dealerLabel.setText("庄家：未定");
            dealerLabel.setColor(Color.WHITE);
        }

        Rank[] levels = engine.getTeamLevels();
        teamLevelLabel.setText("你的队伍：" + levels[0].getDisplayName()
            + " | 对方队伍：" + levels[1].getDisplayName());

        infoPanel.pack();
        infoPanel.setPosition(viewW - infoPanel.getWidth() - DesignTokens.SPACE_M,
            viewH - infoPanel.getHeight() - DesignTokens.SPACE_M);
        // 信息面板宽度随主牌/进贡等文案变化；重排后同步重算顶部状态栏空档，
        // 避免播放中状态栏可用宽度滞后而与信息面板重叠或留白（CodeRabbit 指摘）。
        if (viewW > 0 && viewH > 0) {
            layoutStatusBar(viewW, viewH);
        }
    }

    private void updatePlayersPanel() {
        int dealerIdx = engine.getTrumpInfo() != null ? engine.getDealerIndex() : -1;
        for (int i = 0; i < 4; i++) {
            Label label = playerNameLabels[i];
            if (label == null) {
                continue;
            }
            // 牌数只显示自己的：四家每墩起手张数一致，其余三家重复展示属冗余（issue #219）
            String name = players[i].getName();
            if (i == 0) {
                name = name + "（" + players[i].getHand().size() + "）";
            }
            if (i == dealerIdx) {
                name = name + " [庄]";
            }
            label.setText(name);
            if (i == currentHighlightIdx) {
                label.setColor(Theme.STATUS);
            } else if (i == dealerIdx) {
                label.setColor(Theme.ACCENT);
            } else {
                label.setColor(Theme.FOREGROUND);
            }
            label.pack();
            // 顶部搭档名称按实际宽度水平居中，避免追加庄家标记后向右偏移
            if (i == 2 && viewW > 0) {
                label.setX((viewW - label.getWidth()) / 2f);
            }
        }
    }

    private void updateTrackerPanel() {
        if (!config.isTrackerEnabled()) {
            trackerTable.setVisible(false);
            // 隐藏记牌器时，右侧玩家名牌复位到竖直居中位置
            if (playerNameLabels[3] != null) {
                playerNameLabels[3].setPosition(viewW - 150, viewH / 2f);
            }
            return;
        }
        trackerTable.setVisible(true);
        trackerTable.clearChildren();
        trackerTable.defaults().pad(2).padLeft(6).padRight(6);

        TrumpInfo trackerTrump = engine == null ? null : engine.getTrumpInfo();
        Suit trumpSuit = trackerTrump == null ? null : trackerTrump.getTrumpSuit();
        int columns = Suit.values().length + 1;

        // 标题行：标注"记牌器"与当前主牌花色，帮助玩家快速定位主牌列
        String titleText = "记牌器";
        if (trumpSuit != null) {
            titleText += "  主牌：" + trumpSuit.getDisplayName();
        }
        Label trackerTitle = trackerCell(titleText, true, Assets.GOLD);
        trackerTable.add(trackerTitle).colspan(columns).center().padBottom(4).row();

        trackerTable.add(trackerCell("牌面", true, Color.WHITE)).width(42).left();
        for (Suit suit : Suit.values()) {
            // 主牌花色表头用金色突出，其余红花色偏红、黑花色白色
            Color c = suit == trumpSuit ? Assets.GOLD
                : suit.getColor().equals("red") ? new Color(1f, 0.4f, 0.4f, 1f) : Color.WHITE;
            trackerTable.add(trackerSuitCell(suit, c)).size(22, 22);
        }
        trackerTable.row();

        for (Rank rank : Rank.values()) {
            if (rank == Rank.SMALL_JOKER || rank == Rank.BIG_JOKER) {
                continue;
            }
            // 分牌(5/10/K)点数用金色标注，方便追踪场上分值
            boolean pointRank = rank == Rank.FIVE || rank == Rank.TEN || rank == Rank.KING;
            Color rankColor = pointRank ? Assets.GOLD : Color.WHITE;
            trackerTable.add(trackerCell(rank.getDisplayName(), false, rankColor)).width(42).left();
            for (Suit suit : Suit.values()) {
                int remaining = remainingBySuitAndRank(suit, rank);
                Color c;
                if (remaining == 0) {
                    c = new Color(0.4f, 0.4f, 0.4f, 1f); // 已出尽：灰显
                } else if (suit == trumpSuit) {
                    c = Assets.STATUS; // 主牌花色列高亮
                } else {
                    c = Color.WHITE;
                }
                trackerTable.add(trackerCell(String.valueOf(remaining), false, c)).width(28).center();
            }
            trackerTable.row();
        }

        trackerTable.add(trackerCell("小王", false, Color.WHITE)).width(42).left();
        trackerTable.add(trackerCell(String.valueOf(jokerRemaining(Rank.SMALL_JOKER)), false, Color.WHITE))
            .width(28).center();
        trackerTable.row();
        trackerTable.add(trackerCell("大王", false, Color.WHITE)).width(42).left();
        trackerTable.add(trackerCell(String.valueOf(jokerRemaining(Rank.BIG_JOKER)), false, Assets.GOLD))
            .width(28).center();

        trackerTable.pack();
        trackerTable.setPosition(viewW - trackerTable.getWidth() - DesignTokens.SPACE_M,
            infoPanel.getY() - trackerTable.getHeight() - 10);

        // 右侧玩家名牌下移到记牌器下方，避免与记牌器重合
        if (playerNameLabels[3] != null) {
            float y = Math.min(viewH / 2f, trackerTable.getY() - 36);
            playerNameLabels[3].setPosition(viewW - 150, y);
        }
    }

    private Label trackerCell(String text, boolean bold, Color color) {
        Label label = new Label(text, assets.getLabelStyleSmall());
        label.setColor(color);
        return label;
    }

    /** 记牌器表头的花色格：用程序绘制的花色纹理，避免 ♠♥♦♣ 在系统字体缺字形时显示方块。 */
    private Image trackerSuitCell(Suit suit, Color color) {
        Image image = new Image(new TextureRegionDrawable(new TextureRegion(assets.getSuitTexture(suit))));
        image.setColor(color);
        return image;
    }

    /** 卡牌在状态文本中的中文名：花色用中文（黑桃A），避免 ♠♥♦♣ 符号在字体缺字形时显示方块。 */
    private static String cardName(Card card) {
        if (card.getSuit() == null) {
            return card.getRank().getDisplayName();
        }
        return card.getSuit().getDisplayName() + card.getRank().getDisplayName();
    }

    private int remainingBySuitAndRank(Suit suit, Rank rank) {
        int played = 0;
        for (Card c : cardTracker.getPlayedCards()) {
            if (c.getSuit() == suit && c.getRank() == rank) {
                played++;
            }
        }
        int inHand = 0;
        for (Card c : players[0].getHand()) {
            if (c.getSuit() == suit && c.getRank() == rank) {
                inHand++;
            }
        }
        return 3 - played - inHand;
    }

    private int jokerRemaining(Rank jokerRank) {
        int played = 0;
        for (Card c : cardTracker.getPlayedCards()) {
            if (c.getRank() == jokerRank) {
                played++;
            }
        }
        int inHand = 0;
        for (Card c : players[0].getHand()) {
            if (c.getRank() == jokerRank) {
                inHand++;
            }
        }
        return 3 - played - inHand;
    }

    // ======================== 工具 ========================

    private List<Card> sortForDisplay(List<Card> hand, TrumpInfo trumpInfo) {
        List<Card> sorted = new ArrayList<>(hand);
        TrumpInfo ti = trumpInfo;
        if (ti == null) {
            // 主牌花色尚未确定（如首局亮王前）：王、常主 2、当前级牌恒为主牌，
            // 用"无花色但带已知级牌"的临时主牌信息排序，先把这些恒定主牌归入主牌区，
            // 方便玩家据此评估主牌实力、决定是否亮王（item 1：亮王前先排序）。
            Rank level = engine != null && engine.getTeamLevels() != null
                ? engine.getTeamLevels()[players[0].getTeam()] : null;
            ti = new TrumpInfo(null, level);
        }
        Suit ts = ti.getTrumpSuit();
        final TrumpInfo sortTrump = ti;
        sorted.sort((a, b) -> {
            int ga = displayGroup(a, sortTrump);
            int gb = displayGroup(b, sortTrump);
            if (ga != gb) {
                return Integer.compare(ga, gb);
            }
            if (ga == 0) {
                return Integer.compare(b.getRank().getValue(), a.getRank().getValue());
            }
            if (ga == 1 || ga == 2) {
                boolean aTS = ts != null && a.getSuit() == ts;
                boolean bTS = ts != null && b.getSuit() == ts;
                if (aTS != bTS) {
                    return aTS ? -1 : 1;
                }
                return Integer.compare(
                    a.getSuit() == null ? 99 : suitDisplayOrder(a.getSuit()),
                    b.getSuit() == null ? 99 : suitDisplayOrder(b.getSuit()));
            }
            if (ga == 3) {
                return Integer.compare(
                    TrumpInfo.effectiveRankStrength(b.getRank()),
                    TrumpInfo.effectiveRankStrength(a.getRank()));
            }
            int suitCmp = Integer.compare(
                a.getSuit() == null ? 99 : suitDisplayOrder(a.getSuit()),
                b.getSuit() == null ? 99 : suitDisplayOrder(b.getSuit()));
            if (suitCmp != 0) {
                return suitCmp;
            }
            return Integer.compare(
                TrumpInfo.effectiveRankStrength(b.getRank()),
                TrumpInfo.effectiveRankStrength(a.getRank()));
        });
        return sorted;
    }

    private int suitDisplayOrder(Suit suit) {
        return switch (suit) {
            case SPADE -> 0;
            case HEART -> 1;
            case CLUB -> 2;
            case DIAMOND -> 3;
        };
    }

    private int displayGroup(Card card, TrumpInfo trumpInfo) {
        Rank rank = card.getRank();
        if (rank == Rank.BIG_JOKER || rank == Rank.SMALL_JOKER) {
            return 0;
        }
        if (rank == trumpInfo.getTrumpRank()) {
            return 1;
        }
        if (rank == Rank.TWO) {
            return 2;
        }
        if (trumpInfo.getTrumpSuit() != null && card.getSuit() == trumpInfo.getTrumpSuit()) {
            return 3;
        }
        return 4;
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
    }

    private void schedule(float delaySeconds, Runnable runnable) {
        stage.addAction(Actions.sequence(Actions.delay(delaySeconds), Actions.run(runnable)));
    }

    @Override
    public void dispose() {
        // 标记销毁并关闭后台 AI 线程，避免线程泄漏；在途任务回主线程时会因 disposed 短路。
        disposed = true;
        cancelPendingAiTask();
        aiExecutor.shutdownNow();
        super.dispose();
    }
}
