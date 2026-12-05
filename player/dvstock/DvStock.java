import java.lang.reflect.Method;

/**
 * Reads or sets the stock Dolby Vision on/off setting through the vendor's own systemcontrol API
 * (com.droidlogic.app.SystemControlManager, the same calls the stock settings make).
 * Run as root: CLASSPATH=dvstock.dex:/vendor/framework/droidlogic.software.core.jar app_process / DvStock get|on|off
 */
public class DvStock {
    public static void main(String[] a) throws Exception {
        Class<?> c = Class.forName("com.droidlogic.app.SystemControlManager");
        Object sc = c.getMethod("getInstance").invoke(null);
        Method env = c.getMethod("getBootenv", String.class, String.class);
        Method tv = c.getMethod("isTvSupportDolbyVision");
        Method type = c.getMethod("getDolbyVisionType");
        String cmd = a.length > 0 ? a[0] : "get";
        if (cmd.equals("on") || cmd.equals("off")) {
            int v = cmd.equals("on") ? 1 : 0;
            Method set = c.getMethod("setDolbyVisionEnable", int.class);
            set.invoke(sc, v);
            System.out.println("setDolbyVisionEnable(" + v + ") done");
        } else if (!cmd.equals("get")) {
            System.out.println("usage: DvStock get|on|off");
            System.exit(2);
        }
        System.out.println("dv_enable=" + env.invoke(sc, "ubootenv.var.dv_enable", "unset"));
        System.out.println("dolby_status=" + env.invoke(sc, "ubootenv.var.dolby_status", "unset"));
        System.out.println("user_prefer_dv_type=" + env.invoke(sc, "ubootenv.var.user_prefer_dv_type", "unset"));
        System.out.println("tv_dv=" + tv.invoke(sc));
        System.out.println("dv_type=" + type.invoke(sc));
    }
}
