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
package com.tlcsdm.game.daliandagunzifx.ui;

import com.badlogic.gdx.graphics.Color;

/**
 * UI 设计 token 的单一来源（对应审计 E.1「设计系统」，解决 UI-04 颜色/尺寸散落）。
 * <p>
 * 这里集中管理<strong>主题无关</strong>的常量：间距、字号、卡牌尺寸，以及与主题无关的基础调色板
 * （扑克花色色、王牌色、牌背/牌面、金色强调、按钮/弹窗/输入框等控件色）。花色「红桃恒红、黑桃恒黑」
 * 这类语义与深/浅主题无关，故放在此处；<strong>随主题变化</strong>的背景/面板/前景/强调色由
 * {@link Theme} 负责。
 * <p>
 * 约定：新增视觉元素一律从 {@code DesignTokens} / {@link Theme} 取值，禁止在 {@link CardActor}、
 * {@code GameScreen} 等处内联硬编码颜色与魔法数。
 *
 * @author unknowIfGuestInDream
 */
public final class DesignTokens {

    private DesignTokens() {
    }

    // ======================== 间距（替代布局中的魔法数）========================
    public static final float SPACE_XS = 4f;
    public static final float SPACE_S = 8f;
    public static final float SPACE_M = 12f;
    public static final float SPACE_L = 20f;
    public static final float SPACE_XL = 32f;

    // ======================== 字号（原散落在 Assets.genFont 调用处）========================
    public static final int FONT_SMALL = 14;
    public static final int FONT_MEDIUM = 18;
    public static final int FONT_LARGE = 28;
    public static final int FONT_TITLE = 48;
    public static final int FONT_CARD_CORNER = 15;
    public static final int FONT_CARD_CENTER = 30;

    // ======================== 卡牌尺寸 ========================
    public static final float CARD_WIDTH = 80f;
    public static final float CARD_HEIGHT = 106f;
    /** 卡牌柔和投影的偏移与透明度（增强牌面层次，见审计 E.3「柔和阴影」）。 */
    public static final float CARD_SHADOW_OFFSET = 3f;
    public static final float CARD_SHADOW_ALPHA = 0.22f;

    // ======================== 牌桌基色（由 Theme 决定深/浅主题取哪一个）========================
    public static final Color TABLE_DARK = rgb(0x1a1a2e);
    /** 浅色主题桌布：较原 0x2d8a4e 略提亮，使深色前景文字在桌面上也有足够对比度（UI-01）。 */
    public static final Color TABLE_LIGHT = rgb(0x3fa968);

    // ======================== 扑克花色 / 王牌色（主题无关）========================
    public static final Color SPADE = rgb(0x1a1a1a);
    public static final Color HEART = rgb(0xcc0000);
    public static final Color DIAMOND = rgb(0x0066bb);
    public static final Color CLUB = rgb(0x228833);
    public static final Color JOKER_SMALL = rgb(0x333333);

    // ======================== 卡牌面板 ========================
    public static final Color CARD_FACE = new Color(Color.WHITE);
    public static final Color CARD_BORDER = new Color(0.6f, 0.6f, 0.6f, 1f);
    public static final Color CARD_BACK = rgb(0x2255aa);
    public static final Color CARD_BACK_INNER = new Color(0.08f, 0.26f, 0.6f, 1f);
    public static final Color CARD_SHADOW = new Color(0f, 0f, 0f, 1f);

    // ======================== 强调 / 控件色（主题无关）========================
    public static final Color GOLD = rgb(0xffd700);
    public static final Color STATUS_YELLOW = rgb(0xffdd57);
    /** 出牌区"当前最大"角标的深色字（金色底上保证可读），issue #219 实时提示哪家牌最大。 */
    public static final Color TRICK_WINNER_TEXT = rgb(0x1a1a2e);
    public static final Color GOLD_BTN = rgb(0xd4af37);
    public static final Color GOLD_BTN_DOWN = rgb(0xb8962d);
    public static final Color GOLD_BTN_OVER = rgb(0xe5c040);

    // ======================== "当前最大"奖章徽章（issue #221 美化：单字「大」+ 金色奖章）========================
    /** 徽章直径（圆形奖章）。 */
    public static final float BADGE_SIZE = 42f;
    /** 金环宽度：外圈深金、内芯亮金，形成立体奖章层次。 */
    public static final float BADGE_RING = 3.5f;
    /** 徽章外圈（深金描边）。 */
    public static final Color BADGE_RING_COLOR = rgb(0xb8962d);
    /** 徽章内芯（亮金）。 */
    public static final Color BADGE_FACE = rgb(0xffd700);
    public static final Color DANGER = rgb(0xcc0000);
    public static final Color DANGER_DOWN = rgb(0x990000);
    public static final Color DANGER_OVER = rgb(0xdd2222);
    public static final Color DISABLED = rgb(0x888888);
    public static final Color DISABLED_FG = rgb(0xdddddd);
    public static final Color WINDOW_BG = new Color(0.12f, 0.12f, 0.18f, 0.96f);
    public static final Color FIELD_BG = new Color(1f, 1f, 1f, 0.12f);
    public static final Color FIELD_SELECTION = new Color(0.3f, 0.5f, 0.9f, 0.5f);

    /** 由 {@code 0xRRGGBB} 构造不透明颜色。 */
    static Color rgb(int hex) {
        return new Color(
            ((hex >> 16) & 0xff) / 255f,
            ((hex >> 8) & 0xff) / 255f,
            (hex & 0xff) / 255f,
            1f);
    }
}
