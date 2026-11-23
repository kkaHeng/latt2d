package com.ahheng.latt2d.demo;

// Demo 信息:主页导航条目
public record DemoInfo(String title, String description, String category,
                       Class<? extends UiPage> pageClass) {
}
