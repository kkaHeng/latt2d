package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.service.Model;

// 布局模型
public class LattModel extends BaseService implements Model {

    @Override
    public int colStart() {
        return 0;
    }

    @Override
    public int rowStart() {
        return 0;
    }

    @Override
    public int colEnd() {
        return -1;
    }

    @Override
    public int rowEnd() {
        return -1;
    }

    @Override
    public float offsetX() {
        return 0;
    }

    @Override
    public float offsetY() {
        return 0;
    }

    @Override
    public int contentWidth() {
        return 0;
    }

    @Override
    public int contentHeight() {
        return 0;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

}
