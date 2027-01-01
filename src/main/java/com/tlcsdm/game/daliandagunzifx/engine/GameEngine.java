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
package com.tlcsdm.game.daliandagunzifx.engine;

import com.tlcsdm.game.daliandagunzifx.model.Card;
import com.tlcsdm.game.daliandagunzifx.model.Deck;
import com.tlcsdm.game.daliandagunzifx.model.PlayType;
import com.tlcsdm.game.daliandagunzifx.model.Rank;
import com.tlcsdm.game.daliandagunzifx.model.Suit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class GameEngine {

    private final Player[] players;
    private TrumpInfo trumpInfo;
    private GamePhase phase;
    private int currentPlayerIndex;
    private int dealerIndex;
    private List<Card> kitty;
    @SuppressWarnings("unchecked")
    private final List<Card>[] currentTrickCards = new List[4];
    private PlayType currentTrickPlayType;
    private int currentTrickLeader;
    private int trickCardsPlayed;
    private int totalCardsPlayed;
    private int defenderPoints;
    private final Rank[] teamLevels;
    private int roundNumber;
    private int previousWinningTeam;
    private int previousTributeCount;
    private boolean lastTrickWonByDefender;
    private int nextDealerIndex;
    // 本局结算是否已应用升级写回：保证同一局的结算只升一次级（幂等），避免重复结算重复升级。
    private boolean roundResultApplied;
    // 是否已有队伍"打碎10"赢下整局游戏（升级写回时置位，开新游戏 resetLevelsForNewGame 清零）。
    private boolean gameWon;
    // 活棒（true）：领出棒子/滚子时，跟牌方不强制拆/保持牌组，可自由出同花色单张等。
    // 死棒（false）：跟牌方手中有同花色对子/三条时必须保持牌组完整。默认活棒。
    private boolean liveBang = true;
    /**
     * 当前局叫主阶段已亮主牌张数（0=无人亮，1=有人亮1张，2=有人亮2张，…）。
     * 抢主时必须亮的张数严格大于此值。
     */
    private int declaredTrumpCount = 0;

    public GameEngine(Player[] players) {
        if (players.length != 4) {
            throw new IllegalArgumentException("Exactly 4 players required");
        }
        this.players = players;
        this.teamLevels = new Rank[]{Rank.THREE, Rank.THREE};
        this.kitty = new ArrayList<>();
        this.roundNumber = 0;
        this.phase = GamePhase.ROUND_END;
        this.previousWinningTeam = -1;
        this.previousTributeCount = 0;
        this.lastTrickWonByDefender = false;
        this.nextDealerIndex = -1;
    }

    /**
     * 是否为活棒模式。活棒（默认）下，领出棒子/滚子时跟牌方不强制保持同花色牌组完整。
     */
    public boolean isLiveBang() {
        return liveBang;
    }

    /**
     * 设置活棒/死棒模式。{@code true} 为活棒（不强制保持牌组），{@code false} 为死棒（强制保持牌组）。
     */
    public void setLiveBang(boolean liveBang) {
        this.liveBang = liveBang;
    }

    public void startNewRound() {
        startNewRound(new Random());
    }

    /**
     * 使用指定随机源开始新一局，便于可复现的自对弈评估与性能回归（固定种子 → 固定发牌）。
     * 除洗牌随机源外，其余逻辑与无参 {@link #startNewRound()} 完全一致。
     *
     * @param rng 洗牌随机源，不能为 {@code null}
     */
    public void startNewRound(Random rng) {
        roundNumber++;
        defenderPoints = 0;
        totalCardsPlayed = 0;
        trickCardsPlayed = 0;
        lastTrickWonByDefender = false;
        roundResultApplied = false;
        currentTrickPlayType = null;
        kitty = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            currentTrickCards[i] = null;
            players[i].getHand().clear();
        }

        Deck deck = new Deck();
        deck.shuffle(rng);

        // Deal 39 cards to each player
        for (int i = 0; i < 4; i++) {
            players[i].addCards(deck.deal(39));
        }
        // Remaining 6 cards go to kitty
        kitty = deck.deal(6);

        phase = GamePhase.DEALING;
        declaredTrumpCount = 0;
    }

    public boolean isTributeRequired() {
        return previousTributeCount > 0;
    }

    public void performTribute(int giverIndex, Card tributeCard, Card returnCard) {
        if (!isTributeRequired()) {
            throw new IllegalStateException("Tribute is not required");
        }
        Player giver = players[giverIndex];
        if (giver.getTeam() == previousWinningTeam) {
            throw new IllegalArgumentException("Winning team cannot give tribute");
        }
        if (!giver.hasCards(List.of(tributeCard))) {
            throw new IllegalArgumentException("Giver does not have the tribute card");
        }

        // Find a player on the winning team to receive tribute (the dealer/banker)
        int receiverIndex = getTributeReceiverIndex();
        Player receiver = players[receiverIndex];
        if (!receiver.hasCards(List.of(returnCard))) {
            throw new IllegalArgumentException("Receiver does not have the return card");
        }

        giver.removeCards(List.of(tributeCard));
        receiver.addCards(List.of(tributeCard));
        receiver.removeCards(List.of(returnCard));
        giver.addCards(List.of(returnCard));
    }

    public void finishTribute() {
        // 进贡完成后恢复到 PREPARING_KITTY 阶段，庄家可继续扣牌
        phase = GamePhase.PREPARING_KITTY;
    }

    public int getPreviousWinningTeam() {
        return previousWinningTeam;
    }

    public int getPreviousTributeCount() {
        return previousTributeCount;
    }

    public String performAutoTribute() {
        if (!isTributeRequired()) {
            return null;
        }
        StringBuilder messages = new StringBuilder();

        // 进贡只由一名玩家进行：庄家的上家（坐在庄家前一位的闲家）向庄家进贡。
        int giverIndex = getTributeGiverIndex();
        if (giverIndex < 0) return null;
        Player giver = players[giverIndex];

        for (int t = 0; t < previousTributeCount; t++) {
            // 由固定的进贡方（庄家上家）取其当前最大的牌进贡
            Card bestCard = null;
            for (Card c : giver.getHand()) {
                if (bestCard == null || cardSortValue(c) > cardSortValue(bestCard)) {
                    bestCard = c;
                }
            }
            if (bestCard == null) break;

            // Find the winning team player to receive (the dealer/banker)
            int receiverIndex = getTributeReceiverIndex();
            Player receiver = receiverIndex >= 0 ? players[receiverIndex] : null;
            if (receiver == null) break;

            // Receiver returns their lowest non-joker card
            Card returnCard = null;
            for (Card c : receiver.getHand()) {
                if (c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER) {
                    if (returnCard == null || cardSortValue(c) < cardSortValue(returnCard)) {
                        returnCard = c;
                    }
                }
            }
            if (returnCard == null) {
                returnCard = receiver.getHand().stream()
                    .min(Comparator.comparingInt(this::cardSortValue))
                    .orElse(null);
            }
            if (returnCard == null) break;

            giver.removeCards(List.of(bestCard));
            receiver.addCards(List.of(bestCard));
            receiver.removeCards(List.of(returnCard));
            giver.addCards(List.of(returnCard));

            if (!messages.isEmpty()) messages.append("；");
            messages.append(giver.getName()).append(" 进贡 ").append(bestCard.getDisplayName())
                .append("，").append(receiver.getName()).append(" 还 ").append(returnCard.getDisplayName());
        }

        phase = GamePhase.DEALING;
        return messages.isEmpty() ? null : messages.toString();
    }

    private int cardSortValue(Card card) {
        if (card.getRank() == Rank.BIG_JOKER) return 1000;
        if (card.getRank() == Rank.SMALL_JOKER) return 999;
        return TrumpInfo.effectiveRankStrength(card.getRank());
    }

    /**
     * 查找进贡的玩家及其对应的接收者。进贡由一名玩家进行：庄家的上家向庄家进贡。
     * 返回长度为2的数组：[进贡方索引, 接收方索引]，
     * 或null表示无法进贡。
     */
    public int[] findNextTributeGiverInfo() {
        if (!isTributeRequired()) return null;

        int giverIndex = getTributeGiverIndex();
        if (giverIndex < 0) return null;
        // 进贡方需仍有牌可进
        if (players[giverIndex].getHand().isEmpty()) return null;

        int receiverIndex = getTributeReceiverIndex();
        if (receiverIndex < 0) return null;

        return new int[]{giverIndex, receiverIndex};
    }

    /**
     * 进贡方为庄家的上家（按出牌顺序排在庄家前一位的闲家）。只有这一名玩家向庄家进贡，
     * 而非两名闲家都进贡。
     *
     * @return 进贡方玩家索引，无法确定时返回 -1
     */
    public int getTributeGiverIndex() {
        if (!isTributeRequired()) return -1;
        int receiverIndex = getTributeReceiverIndex();
        if (receiverIndex < 0) return -1;
        int losingTeam = 1 - previousWinningTeam;
        // 庄家的上家 = 出牌顺序中庄家的前一位 = (庄家索引 + 3) % 4
        int upstream = (receiverIndex + 3) % 4;
        if (players[upstream].getTeam() == losingTeam) {
            return upstream;
        }
        // 兜底：若上家不在输方队伍（理论上不会发生），退回为任一输方玩家
        for (int i = 0; i < 4; i++) {
            if (players[i].getTeam() == losingTeam) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 进贡的接收方为庄家。若庄家尚未确定或不在上轮赢家队伍，则退回为赢家队伍的首位玩家。
     *
     * @return 接收进贡的玩家索引，无法确定时返回 -1
     */
    public int getTributeReceiverIndex() {
        if (dealerIndex >= 0 && players[dealerIndex].getTeam() == previousWinningTeam) {
            return dealerIndex;
        }
        for (int i = 0; i < 4; i++) {
            if (players[i].getTeam() == previousWinningTeam) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 获取进贡方的最大牌（即将用于进贡的牌）。
     */
    public Card getTributeCard(int giverIndex) {
        Card bestCard = null;
        for (Card c : players[giverIndex].getHand()) {
            if (bestCard == null || cardSortValue(c) > cardSortValue(bestCard)) {
                bestCard = c;
            }
        }
        return bestCard;
    }

    /**
     * 执行进贡的"给"步骤：进贡方将贡牌转给接收方。
     */
    public void executeTributeGive(int giverIndex, Card tributeCard, int receiverIndex) {
        players[giverIndex].removeCards(List.of(tributeCard));
        players[receiverIndex].addCards(List.of(tributeCard));
    }

    /**
     * 执行进贡的"还"步骤：接收方将回贡牌还给进贡方。
     */
    public void executeTributeReturn(int receiverIndex, Card returnCard, int giverIndex) {
        players[receiverIndex].removeCards(List.of(returnCard));
        players[giverIndex].addCards(List.of(returnCard));
    }

    /**
     * AI自动选择回贡牌（最小的非王牌）。
     */
    public Card autoSelectReturnCard(int receiverIndex) {
        Player receiver = players[receiverIndex];
        Card returnCard = null;
        for (Card c : receiver.getHand()) {
            if (c.getRank() != Rank.SMALL_JOKER && c.getRank() != Rank.BIG_JOKER) {
                if (returnCard == null || cardSortValue(c) < cardSortValue(returnCard)) {
                    returnCard = c;
                }
            }
        }
        if (returnCard == null) {
            returnCard = receiver.getHand().stream()
                .min(Comparator.comparingInt(this::cardSortValue))
                .orElse(null);
        }
        return returnCard;
    }

    public void declareTrump(int playerIndex, Suit suit) {
        if (phase != GamePhase.DEALING && phase != GamePhase.DECLARING_TRUMP) {
            throw new IllegalStateException("Cannot declare trump in phase: " + phase);
        }
        dealerIndex = playerIndex;
        Rank currentLevel = teamLevels[players[playerIndex].getTeam()];
        trumpInfo = new TrumpInfo(suit, currentLevel);
        phase = GamePhase.PREPARING_KITTY;

        // Dealer picks up the kitty
        players[dealerIndex].addCards(new ArrayList<>(kitty));
        // Sort all hands
        for (Player player : players) {
            player.sortHand(trumpInfo);
        }
    }

    /**
     * 返回当前叫主阶段已亮的主牌张数（0=无人亮，1=已亮1张，2=已亮2张，…）。
     * 抢主要求亮的张数必须严格大于此值。
     */
    public int getDeclaredTrumpCount() {
        return declaredTrumpCount;
    }

    /**
     * 暂定叫主（竞争性叫主模型）。更新当前庄家、主牌信息和已亮张数，但不改变阶段。
     * 允许后续玩家以更多张数抢主覆盖。
     * 叫主结束后须调用 {@link #finalizeTrumpDeclaration()} 完成阶段切换。
     *
     * @param playerIndex 叫主玩家索引
     * @param suit        选择的主牌花色
     * @param count       本次亮出的同花色当前级别牌张数
     */
    public void tentativeDeclareTrump(int playerIndex, Suit suit, int count) {
        if (phase != GamePhase.DEALING && phase != GamePhase.DECLARING_TRUMP) {
            throw new IllegalStateException("Cannot declare trump in phase: " + phase);
        }
        phase = GamePhase.DECLARING_TRUMP;
        dealerIndex = playerIndex;
        Rank currentLevel = teamLevels[players[playerIndex].getTeam()];
        trumpInfo = new TrumpInfo(suit, currentLevel);
        declaredTrumpCount = count;
    }

    /**
     * 完成叫主阶段，切换到扣底阶段。
     * 须在所有竞争性叫主结束后调用。调用前至少已调用一次 {@link #tentativeDeclareTrump}。
     */
    public void finalizeTrumpDeclaration() {
        if (phase != GamePhase.DECLARING_TRUMP) {
            throw new IllegalStateException("Cannot finalize trump declaration in phase: " + phase);
        }
        phase = GamePhase.PREPARING_KITTY;
        players[dealerIndex].addCards(new ArrayList<>(kitty));
        for (Player player : players) {
            player.sortHand(trumpInfo);
        }
    }

    /**
     * Declares trump with a randomly chosen suit for the given player.
     * Used in the first round where Big Joker holders declare without choosing a suit.
     *
     * @return the randomly chosen suit
     */
    public Suit declareTrumpRandomSuit(int playerIndex) {
        Suit[] suits = Suit.values();
        Suit randomSuit = suits[java.util.concurrent.ThreadLocalRandom.current().nextInt(suits.length)];
        declareTrump(playerIndex, randomSuit);
        return randomSuit;
    }

    /**
     * Check if a player has at least one Big Joker card.
     */
    public boolean playerHasBigJoker(int playerIndex) {
        return players[playerIndex].getHand().stream()
            .anyMatch(c -> c.getRank() == Rank.BIG_JOKER);
    }

    /**
     * For the first round, when no one declares trump, determine trump from the kitty.
     * The suit with the fewest non-joker cards in the kitty becomes trump.
     * A random player is assigned as dealer.
     *
     * @return the index of the player chosen as dealer
     */
    public int declareTrumpFromKitty() {
        if (phase != GamePhase.DEALING && phase != GamePhase.DECLARING_TRUMP) {
            throw new IllegalStateException("Cannot declare trump from kitty in phase: " + phase);
        }

        // Count suits in kitty (non-joker cards only)
        java.util.Map<Suit, Integer> suitCounts = new java.util.EnumMap<>(Suit.class);
        for (Suit s : Suit.values()) {
            suitCounts.put(s, 0);
        }
        for (Card card : kitty) {
            if (card.getSuit() != null) {
                suitCounts.merge(card.getSuit(), 1, Integer::sum);
            }
        }

        // Find the suit with the minimum count (smallest suit)
        Suit minSuit = Suit.SPADE;
        int minCount = Integer.MAX_VALUE;
        for (Suit s : Suit.values()) {
            if (suitCounts.get(s) < minCount) {
                minCount = suitCounts.get(s);
                minSuit = s;
            }
        }

        // Pick a dealer: prefer nextDealerIndex if set, then winning team from previous round
        if (nextDealerIndex >= 0) {
            dealerIndex = nextDealerIndex;
        } else if (previousWinningTeam >= 0) {
            // 上轮赢家队伍优先当庄
            for (int i = 0; i < 4; i++) {
                if (players[i].getTeam() == previousWinningTeam) {
                    dealerIndex = i;
                    break;
                }
            }
        } else {
            dealerIndex = new java.util.Random().nextInt(4);
        }
        Rank currentLevel = teamLevels[players[dealerIndex].getTeam()];
        trumpInfo = new TrumpInfo(minSuit, currentLevel);
        phase = GamePhase.PREPARING_KITTY;

        // Dealer picks up the kitty
        players[dealerIndex].addCards(new ArrayList<>(kitty));
        // Sort all hands
        for (Player player : players) {
            player.sortHand(trumpInfo);
        }

        return dealerIndex;
    }

    /**
     * 使用指定的庄家从底牌确定主牌花色。
     * 用于非首局庄家无法叫主时，保持预定庄家不变。
     *
     * @param specifiedDealer 指定的庄家索引
     * @return 庄家索引
     */
    public int declareTrumpFromKittyForDealer(int specifiedDealer) {
        if (phase != GamePhase.DEALING && phase != GamePhase.DECLARING_TRUMP) {
            throw new IllegalStateException("Cannot declare trump from kitty in phase: " + phase);
        }

        java.util.Map<Suit, Integer> suitCounts = new java.util.EnumMap<>(Suit.class);
        for (Suit s : Suit.values()) {
            suitCounts.put(s, 0);
        }
        for (Card card : kitty) {
            if (card.getSuit() != null) {
                suitCounts.merge(card.getSuit(), 1, Integer::sum);
            }
        }

        Suit minSuit = Suit.SPADE;
        int minCount = Integer.MAX_VALUE;
        for (Suit s : Suit.values()) {
            if (suitCounts.get(s) < minCount) {
                minCount = suitCounts.get(s);
                minSuit = s;
            }
        }

        dealerIndex = specifiedDealer;
        Rank currentLevel = teamLevels[players[dealerIndex].getTeam()];
        trumpInfo = new TrumpInfo(minSuit, currentLevel);
        phase = GamePhase.PREPARING_KITTY;

        players[dealerIndex].addCards(new ArrayList<>(kitty));
        for (Player player : players) {
            player.sortHand(trumpInfo);
        }

        return dealerIndex;
    }

    public boolean isFirstRound() {
        return roundNumber == 1;
    }

    public void setKitty(List<Card> kittyCards) {
        if (phase != GamePhase.PREPARING_KITTY) {
            throw new IllegalStateException("Cannot set kitty in phase: " + phase);
        }
        if (kittyCards.size() != 6) {
            throw new IllegalArgumentException("Kitty must contain exactly 6 cards");
        }
        if (!players[dealerIndex].hasCards(kittyCards)) {
            throw new IllegalArgumentException("Dealer does not have all specified kitty cards");
        }

        players[dealerIndex].removeCards(kittyCards);
        kitty = new ArrayList<>(kittyCards);

        // Sort all hands after kitty is set
        for (Player player : players) {
            player.sortHand(trumpInfo);
        }

        // Start playing phase, dealer leads the first trick
        currentTrickLeader = dealerIndex;
        currentPlayerIndex = dealerIndex;
        phase = GamePhase.PLAYING;
    }

    public boolean isValidPlay(int playerIndex, Card card) {
        return isValidPlay(playerIndex, List.of(card));
    }

    public boolean isValidPlay(int playerIndex, List<Card> cards) {
        if (phase != GamePhase.PLAYING) {
            return false;
        }
        if (playerIndex != currentPlayerIndex) {
            return false;
        }
        if (cards == null || cards.isEmpty()) {
            return false;
        }
        if (!players[playerIndex].hasCards(cards)) {
            return false;
        }

        // Determine play type
        PlayType playType = determinePlayType(cards);

        // Leader must play a valid type
        if (trickCardsPlayed == 0) {
            return playType != null;
        }

        // Follower must match the lead play type card count
        if (currentTrickPlayType != null) {
            int requiredCount = getPlayTypeCardCount(currentTrickPlayType);
            if (cards.size() != requiredCount) {
                return false;
            }
        } else if (playType == null) {
            return false;
        }

        // Must follow the lead suit if possible
        List<Card> leadCards = currentTrickCards[currentTrickLeader];
        Card leadCard = leadCards.get(0);
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        List<Card> suitCardsInHand = players[playerIndex].getCardsOfSuit(leadSuit, trumpInfo);
        int requiredCount = cards.size();

        if (suitCardsInHand.size() >= requiredCount) {
            // Has enough suit cards — all played cards must be of lead suit
            for (Card card : cards) {
                Suit cardSuit = trumpInfo.getEffectiveSuit(card);
                if (cardSuit != leadSuit) {
                    return false;
                }
            }
            // 保持牌组完整（仅死棒模式）：领出棒子(BANG)或滚子(GUNZI)时，跟牌方持有同
            // 花色对子/三条时必须使用；活棒模式（默认）下不做此要求。
            if (!liveBang && !isValidGroupedFollow(cards, suitCardsInHand)) {
                return false;
            }

        } else if (!suitCardsInHand.isEmpty()) {
            // Has some suit cards but not enough — must play all suit cards
            for (Card suitCard : suitCardsInHand) {
                if (!cards.contains(suitCard)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Determines the PlayType for a given list of cards.
     * Returns null if the cards don't form a valid play type.
     */
    public PlayType determinePlayType(List<Card> cards) {
        if (cards == null || cards.isEmpty()) {
            return null;
        }
        if (cards.size() == 1) {
            return PlayType.SINGLE;
        }
        if (cards.size() == 2) {
            Card a = cards.get(0);
            Card b = cards.get(1);
            // BANG (棒): two cards of the same rank and same suit (from different decks)
            if (a.getRank() == b.getRank()
                && java.util.Objects.equals(a.getSuit(), b.getSuit())
                && a.getId() != b.getId()) {
                return PlayType.BANG;
            }
        }
        if (cards.size() == 3) {
            Card a = cards.get(0);
            Card b = cards.get(1);
            Card c = cards.get(2);
            // GUNZI (滚子): three cards of the same rank and same suit (from different decks)
            if (a.getRank() == b.getRank() && b.getRank() == c.getRank()
                && java.util.Objects.equals(a.getSuit(), b.getSuit())
                && java.util.Objects.equals(b.getSuit(), c.getSuit())
                && a.getId() != b.getId() && b.getId() != c.getId() && a.getId() != c.getId()) {
                return PlayType.GUNZI;
            }
        }
        return null;
    }

    private int getPlayTypeCardCount(PlayType playType) {
        return switch (playType) {
            case SINGLE -> 1;
            case PAIR, BANG -> 2;
            case GUNZI -> 3;
        };
    }

    /**
     * Enforces the "keep groups together" follow rule for BANG (pair) and GUNZI
     * (triple) leads. Only applies when the follower plays exclusively lead-suit
     * cards (i.e. has at least as many lead-suit cards as required).
     * <ul>
     *   <li>Lead is a pair: if the follower holds a same-suit pair, the played
     *       cards must form a pair.</li>
     *   <li>Lead is a triple: if the follower holds a same-suit triple, the played
     *       cards must form a triple; otherwise if the follower holds a pair, the
     *       played cards must contain a pair (pair + single).</li>
     * </ul>
     *
     * @param cards           the cards the follower wants to play (all lead suit)
     * @param suitCardsInHand all lead-suit cards currently in the follower's hand
     * @return true if the play respects the grouping rule
     */
    private boolean isValidGroupedFollow(List<Card> cards, List<Card> suitCardsInHand) {
        if (currentTrickPlayType != PlayType.BANG && currentTrickPlayType != PlayType.GUNZI) {
            return true;
        }
        int maxAvailable = maxIdenticalCount(suitCardsInHand);
        if (currentTrickPlayType == PlayType.BANG) {
            // Holding a pair forces a pair to be played
            return maxAvailable < 2 || determinePlayType(cards) == PlayType.BANG;
        }
        // GUNZI lead
        if (maxAvailable >= 3) {
            return determinePlayType(cards) == PlayType.GUNZI;
        }
        if (maxAvailable == 2) {
            // No triple but a pair available — played cards must contain a pair
            return maxIdenticalCount(cards) >= 2;
        }
        return true;
    }

    /**
     * Returns the size of the largest group of identical cards (same suit and rank)
     * within the given list.
     */
    private int maxIdenticalCount(List<Card> cards) {
        Map<String, Integer> counts = new HashMap<>();
        int max = 0;
        for (Card card : cards) {
            String key = (card.getSuit() == null ? "JOKER" : card.getSuit().name())
                + "_" + card.getRank().name();
            int value = counts.merge(key, 1, Integer::sum);
            if (value > max) {
                max = value;
            }
        }
        return max;
    }

    public void playCard(int playerIndex, Card card) {
        playCards(playerIndex, List.of(card));
    }

    public void playCards(int playerIndex, List<Card> cards) {
        if (!isValidPlay(playerIndex, cards)) {
            throw new IllegalArgumentException("Invalid play by player " + playerIndex);
        }

        if (trickCardsPlayed == 0) {
            currentTrickPlayType = determinePlayType(cards);
        }

        currentTrickCards[playerIndex] = new ArrayList<>(cards);
        players[playerIndex].removeCards(cards);
        trickCardsPlayed++;
        totalCardsPlayed += cards.size();

        if (trickCardsPlayed < 4) {
            currentPlayerIndex = (currentPlayerIndex + 1) % 4;
        }
    }

    /**
     * 计算当前墩中暂时赢牌（牌最大）的玩家索引，仅依据<strong>已经出牌</strong>的前
     * {@code playsToConsider} 家判断（从领出者起按出牌顺序）。同牌力时先出者占先；对
     * BANG/GUNZI 墩，只有同牌型的合法跟牌才参与比较。供 {@link #evaluateTrick()}（传 4）
     * 与 {@link #getCurrentTrickWinner()}（传已出牌家数）复用，确保"实时最大"提示与最终
     * 结算的判定口径完全一致。
     *
     * @param playsToConsider 从领出者起、按出牌顺序纳入比较的出牌家数（1..4）
     * @return 暂时赢牌的玩家索引
     */
    private int computeTrickWinner(int playsToConsider) {
        List<Card> leadCards = currentTrickCards[currentTrickLeader];
        Card leadCard = leadCards.get(0);
        Suit leadSuit = trumpInfo.getEffectiveSuit(leadCard);

        int winnerIndex = currentTrickLeader;
        int highestStrength = -1;

        // 从领出者开始按出牌顺序遍历，确保同牌力时先出者赢
        for (int offset = 0; offset < playsToConsider; offset++) {
            int i = (currentTrickLeader + offset) % 4;
            List<Card> playerCards = currentTrickCards[i];
            if (playerCards == null || playerCards.isEmpty()) {
                continue;
            }

            // For BANG/GUNZI tricks, only a valid matching play can compete
            if (currentTrickPlayType == PlayType.BANG || currentTrickPlayType == PlayType.GUNZI) {
                PlayType followerPlayType = determinePlayType(playerCards);
                if (followerPlayType != currentTrickPlayType) {
                    continue;
                }
            }

            // Use the strongest card from each player's play for comparison
            int bestStrength = -1;
            boolean canCompete = false;
            for (Card card : playerCards) {
                Suit cardSuit = trumpInfo.getEffectiveSuit(card);
                int strength = trumpInfo.getCardStrength(card);

                boolean cardCanCompete;
                if (trumpInfo.isTrump(card)) {
                    cardCanCompete = true;
                } else if (cardSuit == leadSuit) {
                    cardCanCompete = true;
                } else {
                    cardCanCompete = false;
                }

                if (cardCanCompete && strength > bestStrength) {
                    bestStrength = strength;
                    canCompete = true;
                }
            }

            if (canCompete && bestStrength > highestStrength) {
                highestStrength = bestStrength;
                winnerIndex = i;
            }
        }
        return winnerIndex;
    }

    /**
     * 返回当前（可能未完成的）一墩中暂时赢牌（牌最大）的玩家索引；本墩尚无人出牌时返回 {@code -1}。
     * 供 UI 在出牌过程中实时提示"当前哪家的牌最大"，判定口径与 {@link #evaluateTrick()} 一致。
     */
    public int getCurrentTrickWinner() {
        if (trumpInfo == null || trickCardsPlayed <= 0
            || currentTrickCards[currentTrickLeader] == null
            || currentTrickCards[currentTrickLeader].isEmpty()) {
            return -1;
        }
        return computeTrickWinner(trickCardsPlayed);
    }

    public int evaluateTrick() {
        if (trickCardsPlayed != 4) {
            throw new IllegalStateException("Trick is not complete");
        }

        int winnerIndex = computeTrickWinner(4);

        // Calculate points in the trick
        int trickPoints = 0;
        for (int i = 0; i < 4; i++) {
            for (Card card : currentTrickCards[i]) {
                trickPoints += card.getPoints();
            }
        }

        // Total cards dealt to players = 39 * 4 = 156
        boolean isLastTrick = totalCardsPlayed >= 156;

        // Last trick: kitty points go to winner doubled
        if (isLastTrick) {
            int kittyPoints = 0;
            for (Card card : kitty) {
                kittyPoints += card.getPoints();
            }
            // Kitty points are doubled and awarded to the last trick winner
            trickPoints += kittyPoints * 2;
        }

        // Add points to defender total if winner is on defending team
        int declarerTeam = players[dealerIndex].getTeam();
        int winnerTeam = players[winnerIndex].getTeam();
        if (winnerTeam != declarerTeam) {
            defenderPoints += trickPoints;
        }

        // Track last trick winner for 抠底 bonus
        if (isLastTrick) {
            lastTrickWonByDefender = (winnerTeam != declarerTeam);
        }

        // Prepare for next trick
        currentTrickLeader = winnerIndex;
        currentPlayerIndex = winnerIndex;
        trickCardsPlayed = 0;
        currentTrickPlayType = null;
        for (int i = 0; i < 4; i++) {
            currentTrickCards[i] = null;
        }

        if (isLastTrick) {
            phase = GamePhase.ROUND_END;
        }

        return winnerIndex;
    }

    private boolean allHandsEmpty() {
        for (Player player : players) {
            if (!player.getHand().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public boolean isRoundOver() {
        return phase == GamePhase.ROUND_END;
    }

    public RoundResult calculateRoundResult() {
        if (phase != GamePhase.ROUND_END) {
            throw new IllegalStateException("Round is not over");
        }
        int declarerTeam = players[dealerIndex].getTeam();
        int bloods = getKittyBloods();
        RoundResult result = new RoundResult(defenderPoints, declarerTeam, bloods, lastTrickWonByDefender);
        previousWinningTeam = result.getWinningTeam();
        previousTributeCount = result.getTributeCount();

        // 根据得分决定下一局庄家：庄家赢→搭档当庄，闲家赢→顺时针下一个闲家当庄
        if (result.isDeclarerWins()) {
            nextDealerIndex = (dealerIndex + 2) % 4; // 搭档
        } else {
            nextDealerIndex = (dealerIndex + 1) % 4; // 顺时针下一个（闲家）
        }

        // 升级写回收敛进引擎（RULE-01/ARCH-01）：作为唯一结算入口在此更新 teamLevels，
        // 并以 roundResultApplied 保证同一局只应用一次（幂等，重复结算不会重复升级）。UI 只读结果。
        if (!roundResultApplied) {
            applyLevelUpgrade(result);
            roundResultApplied = true;
        }
        return result;
    }

    /**
     * 将本局结算的升级级数写回胜利方的 {@link #teamLevels}：从当前级牌加 {@code levelChange} 级，
     * 封顶于 10（超过 10 即"打碎 10"赢下整局，置 {@link #gameWon} 并停在 10）。无升级（0 级）时不改动。
     */
    private void applyLevelUpgrade(RoundResult result) {
        int team = result.getWinningTeam();
        if (team < 0 || result.getLevelChange() <= 0) {
            return;
        }
        int newVal = teamLevels[team].getValue() + result.getLevelChange();
        if (newVal > Rank.TEN.getValue()) {
            gameWon = true;
            teamLevels[team] = Rank.TEN;
            return;
        }
        for (Rank r : Rank.values()) {
            if (r.getValue() == newVal && r != Rank.SMALL_JOKER && r != Rank.BIG_JOKER) {
                teamLevels[team] = r;
                break;
            }
        }
    }

    /**
     * 是否已有队伍"打碎 10"赢下整局游戏。UI 据此展示"游戏结束"并提供"新游戏"。
     */
    public boolean isGameWon() {
        return gameWon;
    }

    /**
     * 开始新一局整局游戏：双方级牌复位为 3、清除"打碎 10"标志。UI 在玩家点击"新游戏"时调用，
     * 替代旧版在 UI 层直接改 {@code getTeamLevels()} 返回数组的做法（封装 teamLevels）。
     */
    public void resetLevelsForNewGame() {
        teamLevels[0] = Rank.THREE;
        teamLevels[1] = Rank.THREE;
        gameWon = false;
    }

    public int getKittyBloods() {
        int bloods = 0;
        for (Card card : kitty) {
            if (card.getRank() == Rank.BIG_JOKER) bloods += 2;
            else if (card.getRank() == Rank.SMALL_JOKER) bloods += 1;
        }
        return bloods;
    }

    public int getCurrentPlayerIndex() {
        return currentPlayerIndex;
    }

    public GamePhase getPhase() {
        return phase;
    }

    public Player[] getPlayers() {
        return players;
    }

    public TrumpInfo getTrumpInfo() {
        return trumpInfo;
    }

    public int getDealerIndex() {
        return dealerIndex;
    }

    public List<Card> getKitty() {
        return kitty;
    }

    /**
     * Returns the current trick as a Card array for backward compatibility.
     * Each element is the first (or only) card played by that player, or null.
     */
    public Card[] getCurrentTrick() {
        Card[] result = new Card[4];
        for (int i = 0; i < 4; i++) {
            if (currentTrickCards[i] != null && !currentTrickCards[i].isEmpty()) {
                result[i] = currentTrickCards[i].get(0);
            }
        }
        return result;
    }

    /**
     * Returns the full list of cards played by each player in the current trick.
     */
    public List<Card>[] getCurrentTrickCards() {
        return currentTrickCards;
    }

    public PlayType getCurrentTrickPlayType() {
        return currentTrickPlayType;
    }

    public int getCurrentTrickLeader() {
        return currentTrickLeader;
    }

    public int getTrickCardsPlayed() {
        return trickCardsPlayed;
    }

    public int getDefenderPoints() {
        return defenderPoints;
    }

    public boolean isLastTrickWonByDefender() {
        return lastTrickWonByDefender;
    }

    public Rank[] getTeamLevels() {
        return teamLevels;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public int getTotalCardsPlayed() {
        return totalCardsPlayed;
    }

    public int getNextDealerIndex() {
        return nextDealerIndex;
    }

    /**
     * 非首局叫主资格（引擎闭环）：统计某玩家以<strong>自己队伍当前级牌</strong>在各花色持有的张数，
     * 返回按 {@link Suit#ordinal()} 索引的计数数组。某花色计数 ≥1 即「持该门级牌、有资格叫该门作主」。
     * UI 与 AI 均复用此方法作为叫主资格的唯一来源。
     *
     * @param playerIndex 玩家索引（0-3）
     * @return 长度为花色数的计数数组（按 {@link Suit#ordinal()}）
     */
    public int[] trumpEligibilityBySuit(int playerIndex) {
        Rank level = teamLevels[players[playerIndex].getTeam()];
        int[] counts = new int[Suit.values().length];
        for (Card card : players[playerIndex].getHand()) {
            if (card.getRank() == level && card.getSuit() != null) {
                counts[card.getSuit().ordinal()]++;
            }
        }
        return counts;
    }

    /**
     * 非首局叫主资格校验：某玩家是否持有 {@code suit} 花色的当前级牌（≥1 张），从而有资格叫该门作主。
     * 处理叫主意图时据此校验玩家所选花色的合法性，与 {@link #trumpEligibilityBySuit(int)} 同源。
     */
    public boolean canDeclareTrumpSuit(int playerIndex, Suit suit) {
        return suit != null && trumpEligibilityBySuit(playerIndex)[suit.ordinal()] >= 1;
    }

    /**
     * 非首局叫主用：返回某玩家用自己队伍当前级牌能叫出的「最硬」花色与张数——取持有级牌张数最多的那门。
     * 与 {@link #trumpEligibilityBySuit(int)} 同源。无任何级牌时返回 {@code null}。
     *
     * @param playerIndex 玩家索引（0-3）
     * @return 长度为 2 的数组 {@code {suit.ordinal(), count}}；无级牌返回 {@code null}
     */
    public int[] bestTrumpBid(int playerIndex) {
        int[] counts = trumpEligibilityBySuit(playerIndex);
        int bestSuit = -1;
        int bestCount = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > bestCount) {
                bestCount = counts[i];
                bestSuit = i;
            }
        }
        if (bestSuit < 0) {
            return null;
        }
        return new int[]{bestSuit, bestCount};
    }

    public GameEngine copy() {
        Player[] newPlayers = new Player[4];
        for (int i = 0; i < 4; i++) {
            newPlayers[i] = players[i].copy();
        }
        GameEngine copy = new GameEngine(newPlayers);
        copy.trumpInfo = this.trumpInfo;
        copy.phase = this.phase;
        copy.currentPlayerIndex = this.currentPlayerIndex;
        copy.dealerIndex = this.dealerIndex;
        copy.kitty = new ArrayList<>(this.kitty);
        for (int i = 0; i < 4; i++) {
            copy.currentTrickCards[i] = this.currentTrickCards[i] != null
                ? new ArrayList<>(this.currentTrickCards[i]) : null;
        }
        copy.currentTrickPlayType = this.currentTrickPlayType;
        copy.currentTrickLeader = this.currentTrickLeader;
        copy.trickCardsPlayed = this.trickCardsPlayed;
        copy.totalCardsPlayed = this.totalCardsPlayed;
        copy.defenderPoints = this.defenderPoints;
        copy.teamLevels[0] = this.teamLevels[0];
        copy.teamLevels[1] = this.teamLevels[1];
        copy.roundNumber = this.roundNumber;
        copy.previousWinningTeam = this.previousWinningTeam;
        copy.previousTributeCount = this.previousTributeCount;
        copy.lastTrickWonByDefender = this.lastTrickWonByDefender;
        copy.nextDealerIndex = this.nextDealerIndex;
        copy.roundResultApplied = this.roundResultApplied;
        copy.gameWon = this.gameWon;
        copy.liveBang = this.liveBang;
        return copy;
    }
}
