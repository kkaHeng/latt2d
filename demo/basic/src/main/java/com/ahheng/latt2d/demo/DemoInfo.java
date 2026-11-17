package com.ahheng.latt2d.demo;

// Demo 信息：主页导航条目
public class DemoInfo {

    private final String title; // 标题
    private final String description; // 描述
    private final String category; // 分类
    private final Class<? extends UiPage> pageClass; // 目标页

    public DemoInfo(String title, String description, String category, Class<? extends UiPage> pageClass) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.pageClass = pageClass;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    // 获取分类
    public String getCategory() {
        return category;
    }

    public Class<? extends UiPage> getPageClass() {
        return pageClass;
    }

}