package com.ahheng.latt2d.demo;

// Demo 信息：主页导航条目
public class DemoInfo {

    private final String title; // 标题
    private final String description; // 描述
    private final Class<? extends DemoPage> pageClass; // 目标页

    public DemoInfo(String title, String description, Class<? extends DemoPage> pageClass) {
        this.title = title;
        this.description = description;
        this.pageClass = pageClass;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Class<? extends DemoPage> getPageClass() {
        return pageClass;
    }

}