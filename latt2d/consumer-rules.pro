# 自定义 View 可能被 LayoutInflater(XML) 或 HDSL 反射实例化，保住标准 View 构造器防止被删
-keepclassmembers public class com.ahheng.latt2d.render.canvas.LattView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keepclassmembers public class com.ahheng.latt2d.render.layout.LattLayout {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
