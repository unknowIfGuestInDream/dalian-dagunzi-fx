/*
 * Copyright (c) 2026 unknowIfGuestInDream.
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
import com.tlcsdm.game.daliandagunzifx.config.AppConfig;

/**
 * 深 / 浅主题调色板的单一来源（对应审计 E.1，解决 UI-01「浅色主题文字不适配」）。
 * <p>
 * 这里的颜色<strong>随主题切换</strong>：背景、面板、桌面上浮动文字（前景/次级前景）、强调与状态色，
 * 深浅两套保持同等可读性。与主题无关的花色/控件色见 {@link DesignTokens}。
 * <p>
 * 实现要点：各颜色均为<strong>可变</strong>的 {@link Color} 实例，切换主题时原地改写其 rgba
 * （{@link #apply(boolean)}），持有其引用的样式会随之更新。界面在设置文字色时通过
 * {@link com.badlogic.gdx.scenes.scene2d.Actor#setColor} 复制当前值，因此每屏构建前调用
 * {@link #refresh()} 即可保证取到当前主题色（{@link BaseStageScreen} 已在构造与 show 时调用）。
 * <p>
 * {@link #apply(boolean)} 为纯函数式映射（不依赖 GL / 文件），便于单元测试。
 *
 * @author unknowIfGuestInDream
 */
public final class Theme {

    private Theme() {
    }

    /** 牌桌背景色。 */
    public static final Color BACKGROUND = new Color();
    /** 信息/记牌器等面板的半透明背景。 */
    public static final Color PANEL = new Color();
    /** 桌面上的主文字色（玩家名、规则条目等）。 */
    public static final Color FOREGROUND = new Color();
    /** 桌面上的次级文字色（副标题、描述等）。 */
    public static final Color FOREGROUND_DIM = new Color();
    /** 强调色（标题、庄家标记、横幅等），深色主题为金色、浅色主题为深琥珀色。 */
    public static final Color ACCENT = new Color();
    /** 状态/提示色（顶部状态栏、当前出牌玩家等）。 */
    public static final Color STATUS = new Color();

    private static Boolean appliedDark = null;

    static {
        // 类加载即套用当前配置主题，避免任何早于首屏的读取取到未初始化颜色。
        refresh();
    }

    /** 当前是否为深色主题（以最近一次 {@link #apply(boolean)} 为准）。 */
    public static boolean isDark() {
        return appliedDark != null && appliedDark;
    }

    /** 读取 {@link AppConfig} 当前主题，若与上次不同则重新套用调色板。 */
    public static void refresh() {
        apply(AppConfig.getInstance().isDarkTheme());
    }

    /**
     * 套用深 / 浅主题调色板（纯函数式：仅改写各 {@link Color} 实例的 rgba）。
     *
     * @param dark {@code true} 深色主题，{@code false} 浅色主题
     */
    public static void apply(boolean dark) {
        if (appliedDark != null && appliedDark == dark) {
            return;
        }
        if (dark) {
            BACKGROUND.set(DesignTokens.TABLE_DARK);
            PANEL.set(0f, 0f, 0f, 0.30f);
            FOREGROUND.set(0.94f, 0.95f, 0.97f, 1f);
            FOREGROUND_DIM.set(0.72f, 0.76f, 0.82f, 1f);
            ACCENT.set(DesignTokens.GOLD);
            STATUS.set(DesignTokens.STATUS_YELLOW);
        } else {
            BACKGROUND.set(DesignTokens.TABLE_LIGHT);
            // 浅色桌布下加深面板，保证面板内白字/彩字对比度（面板内文字在两主题下均保持浅色）。
            PANEL.set(0f, 0.04f, 0.02f, 0.46f);
            // 浅绿桌布明度偏高，桌面浮动文字须取足够深的颜色才可读：以下取值对 TABLE_LIGHT 的
            // WCAG 对比度均 ≥4:1（前景 ~5.2、次级 ~4.6、强调 ~4.8、状态 ~4.1），由 ThemeTest 守护。
            FOREGROUND.set(0.09f, 0.16f, 0.11f, 1f);
            FOREGROUND_DIM.set(0.12f, 0.20f, 0.14f, 1f);
            ACCENT.set(0.25f, 0.14f, 0.0f, 1f);
            STATUS.set(0.42f, 0.09f, 0.0f, 1f);
        }
        appliedDark = dark;
    }
}
