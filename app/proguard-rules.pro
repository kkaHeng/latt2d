# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# 只保留混淆，关闭代码裁剪与优化
-dontshrink
-dontoptimize

# errorprone 注解只在编译期引用 javax.lang.model
-dontwarn javax.lang.model.element.Modifier

# 页面通过类名反射创建，保留页面框架及全部页面类
-keep class com.ahheng.latt2d.demo.UiPage { *; }
-keep class * extends com.ahheng.latt2d.demo.UiPage { *; }