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
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.scenes.scene2d.Actor;

/**
 * 出牌区「当前最大」奖章徽章（issue #221 美化）。
 * <p>
 * 相较旧版扁平金色矩形 + 「最大」两字，改为<strong>单字「大」+ 圆形金色奖章</strong>：外圈深金描边、
 * 内芯亮金、柔和投影，更醒目也更精致。判定仍由引擎
 * {@link com.tlcsdm.game.daliandagunzifx.engine.GameEngine#getCurrentTrickWinner()} 给出，
 * 本组件只负责绘制，所有颜色/尺寸取自 {@link DesignTokens}。
 *
 * @author unknowIfGuestInDream
 */
public class TrickWinnerBadge extends Actor {

    private static final String TEXT = "大";
    private static final GlyphLayout LAYOUT = new GlyphLayout();

    private final Assets assets;
    // 复用的临时色：保存/恢复 batch 颜色，避免 draw 中每帧分配（对齐 CardActor 的 PERF-03 做法）。
    private final Color tmpColor = new Color();

    public TrickWinnerBadge(Assets assets) {
        this.assets = assets;
        setSize(DesignTokens.BADGE_SIZE, DesignTokens.BADGE_SIZE);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float x = getX();
        float y = getY();
        float d = getWidth();
        tmpColor.set(batch.getColor());
        float baseA = tmpColor.a * parentAlpha * getColor().a;

        Texture disc = assets.getDiscTexture();
        // 柔和投影
        drawDisc(batch, disc, x + 2f, y - 2f, d, DesignTokens.CARD_SHADOW, baseA * DesignTokens.CARD_SHADOW_ALPHA);
        // 外圈（深金描边）
        drawDisc(batch, disc, x, y, d, DesignTokens.BADGE_RING_COLOR, baseA);
        // 内芯（亮金）
        float r = DesignTokens.BADGE_RING;
        drawDisc(batch, disc, x + r, y + r, d - 2f * r, DesignTokens.BADGE_FACE, baseA);

        // 居中「大」字：字体色会与 batch 颜色相乘，须先把 batch 颜色复位为白色
        BitmapFont font = assets.getFontLarge();
        LAYOUT.setText(font, TEXT);
        batch.setColor(1f, 1f, 1f, baseA);
        Color t = DesignTokens.TRICK_WINNER_TEXT;
        font.setColor(t.r, t.g, t.b, baseA);
        float tx = x + (d - LAYOUT.width) / 2f;
        float ty = y + (d + LAYOUT.height) / 2f;
        font.draw(batch, TEXT, tx, ty);

        batch.setColor(tmpColor);
    }

    private void drawDisc(Batch batch, Texture disc, float x, float y, float size, Color color, float alpha) {
        batch.setColor(color.r, color.g, color.b, alpha);
        batch.draw(disc, x, y, size, size);
    }
}
