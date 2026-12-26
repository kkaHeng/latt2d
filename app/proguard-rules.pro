# Release 构建保留默认优化规则(proguard-android-optimize.txt)，本文件只补充项目特定的反射保护

# errorprone 注解只在编译期引用 javax.lang.model
-dontwarn javax.lang.model.**

# univocity 的可选 bean/注解模块里有可选引用，CSV/TSV 导入导出只用核心字符串解析，忽略缺失类告警
-dontwarn com.univocity.parsers.**

# 保留行号并统一源文件标记，便于崩溃页阅读堆栈，同时方便用 mapping.txt 还原
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ProxyActivity 按类名字符串 + 无参构造器反射创建页面
# 保留页面类名与无参构造器不被改名/删除；页面内部普通成员仍交给 R8 正常优化和裁剪
-keepnames class * extends com.ahheng.latt2d.demo.UiPage
-keepclassmembers class * extends com.ahheng.latt2d.demo.UiPage {
    <init>();
}

# HDSL 的 HUtils.create() 通过反射查找 View 构造器实例化控件
# 项目自定义控件(LattLayout/ExcelSelector/NoSwipeViewPager 等)大多没有直接 new 调用，必须显式保住构造器
# 只保留构造器、不锁类名，未使用的 View 子类依然可以被 R8 正常裁剪
-keepclassmembers class * extends android.view.View {
    <init>(android.content.Context);
    <init>(android.content.Context, android.util.AttributeSet);
    <init>(android.content.Context, android.util.AttributeSet, int);
    <init>(android.content.Context, android.util.AttributeSet, int, int);
}
