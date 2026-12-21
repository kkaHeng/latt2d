/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.EdgeEffect;

import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.UserInputEdgeEffect;

// 触摸边缘效果
public class LattUserInputEdgeEffect extends BaseService implements UserInputEdgeEffect {

    private final EdgeEffect left, top, right, bottom; // 边缘效果

    public LattUserInputEdgeEffect(Context context) {
        this.left = new EdgeEffect(context);
        this.top = new EdgeEffect(context);
        this.right = new EdgeEffect(context);
        this.bottom = new EdgeEffect(context);
    }

    @Override
    public EdgeEffect getEdgeEffectLeft() {
        return left;
    }

    @Override
    public EdgeEffect getEdgeEffectTop() {
        return top;
    }

    @Override
    public EdgeEffect getEdgeEffectRight() {
        return right;
    }

    @Override
    public EdgeEffect getEdgeEffectBottom() {
        return bottom;
    }

    @Override
    public void pull(float dx, float dy) {
        Scheduler sh = getService(Scheduler.KEY);
        if (sh == null) return;
        int width = sh.getWindowWidth();
        int height = sh.getWindowHeight();
        if (dx > 0) {
            left.onPull(dx / Math.max(1, height));
        } else if (dx < 0) {
            right.onPull(-dx / Math.max(1, height));
        }
        if (dy > 0) {
            top.onPull(dy / Math.max(1, width));
        } else if (dy < 0) {
            bottom.onPull(-dy / Math.max(1, width));
        }
    }

    @Override
    public void absorb(float vx, float vy) {
        if (vx > 0) {
            left.onAbsorb((int) vx);
        } else if (vx < 0) {
            right.onAbsorb((int) -vx);
        }
        if (vy > 0) {
            top.onAbsorb((int) vy);
        } else if (vy < 0) {
            bottom.onAbsorb((int) -vy);
        }
    }

    @Override
    public void release() {
        left.onRelease();
        top.onRelease();
        right.onRelease();
        bottom.onRelease();
    }

    @Override
    public void finish() {
        left.finish();
        top.finish();
        right.finish();
        bottom.finish();
    }

    @Override
    public boolean draw(Canvas canvas) {
        Scheduler sh = getService(Scheduler.KEY);
        if (sh == null) return false;
        int paddingLeft = sh.getWindowLeft();
        int paddingTop = sh.getWindowTop();
        int windowRight = sh.getWindowRight();
        int windowBottom = sh.getWindowBottom();
        int contentWidth = windowRight - paddingLeft;
        int contentHeight = windowBottom - paddingTop;
        boolean drawing = false;
        // 上边:直接铺在内容区左上角,光晕贴住上缘
        if (!top.isFinished()) {
            int save = canvas.save();
            canvas.translate(paddingLeft, paddingTop);
            top.setSize(contentWidth, contentHeight);
            drawing |= top.draw(canvas);
            canvas.restoreToCount(save);
        }
        // 下边:180 度翻转,光晕贴住下缘向上
        if (!bottom.isFinished()) {
            int save = canvas.save();
            canvas.translate(windowRight, windowBottom);
            canvas.rotate(180);
            bottom.setSize(contentWidth, contentHeight);
            drawing |= bottom.draw(canvas);
            canvas.restoreToCount(save);
        }
        // 左边:270 度旋转,光晕贴住左缘向右
        if (!left.isFinished()) {
            int save = canvas.save();
            canvas.translate(paddingLeft, windowBottom);
            canvas.rotate(270);
            left.setSize(contentHeight, contentWidth);
            drawing |= left.draw(canvas);
            canvas.restoreToCount(save);
        }
        // 右边:90 度旋转,光晕贴住右缘向左
        if (!right.isFinished()) {
            int save = canvas.save();
            canvas.translate(windowRight, paddingTop);
            canvas.rotate(90);
            right.setSize(contentHeight, contentWidth);
            drawing |= right.draw(canvas);
            canvas.restoreToCount(save);
        }
        return drawing;
    }
}
