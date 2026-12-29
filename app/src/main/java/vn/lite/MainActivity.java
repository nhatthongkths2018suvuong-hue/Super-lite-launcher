package vn.lite;
import android.app.*;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
  static class App { String id, pkg, label; Drawable icon; }
  interface Pick { void on(String id); }
  final Map<String, App> apps = new HashMap<>();
  final List<String> sorted = new ArrayList<>();
  HomeView home;
  Dialog panel;
  final BroadcastReceiver receiver = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      if (Intent.ACTION_TIME_TICK.equals(i.getAction())) home.invalidate(); else load();
    }
  };

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    home = new HomeView(this);
    home.setFitsSystemWindows(true);
    setContentView(home);
    IntentFilter f = new IntentFilter();
    f.addAction(Intent.ACTION_PACKAGE_ADDED);
    f.addAction(Intent.ACTION_PACKAGE_REMOVED);
    f.addAction(Intent.ACTION_PACKAGE_CHANGED);
    f.addDataScheme("package");
    registerReceiver(receiver, f);
    registerReceiver(receiver, new IntentFilter(Intent.ACTION_TIME_TICK));
    load();
  }
  protected void onDestroy() { unregisterReceiver(receiver); super.onDestroy(); }
  protected void onResume() { super.onResume(); home.invalidate(); }
  protected void onNewIntent(Intent i) { super.onNewIntent(i); close(); home.goTo(0); }
  public void onBackPressed() {}

  void load() {
    new Thread(() -> {
      PackageManager pm = getPackageManager();
      Map<String, App> m = new HashMap<>();
      Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
      for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
        App a = new App();
        a.pkg = r.activityInfo.packageName;
        if (a.pkg.equals(getPackageName())) continue;
        a.id = new ComponentName(a.pkg, r.activityInfo.name).flattenToString();
        a.label = r.loadLabel(pm).toString();
        a.icon = r.loadIcon(pm);
        m.put(a.id, a);
      }
      List<String> s = new ArrayList<>(m.keySet());
      java.text.Collator col = java.text.Collator.getInstance();
      Collections.sort(s, (x, y) -> col.compare(m.get(x).label, m.get(y).label));
      runOnUiThread(() -> {
        apps.clear(); apps.putAll(m);
        sorted.clear(); sorted.addAll(s);
        close();
        home.ready();
      });
    }).start();
  }

  void launch(String id) {
    close();
    try {
      startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
          .setComponent(ComponentName.unflattenFromString(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (Exception e) { toast("Không mở được ứng dụng"); }
  }
  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
  void close() { if (panel != null) panel.dismiss(); panel = null; }

  void menu(String[] items, Runnable... run) {
    new AlertDialog.Builder(this).setItems(items, (d, i) -> run[i].run()).show();
  }
  void uninstall(String id) {
    App a = apps.get(id);
    if (a == null) return;
    try {
      boolean sys = (getPackageManager().getApplicationInfo(a.pkg, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0;
      // Ứng dụng hệ thống: mở trang thông tin để tắt
      startActivity(new Intent(sys ? Settings.ACTION_APPLICATION_DETAILS_SETTINGS : Intent.ACTION_DELETE,
          Uri.parse("package:" + a.pkg)));
    } catch (Exception e) { toast("Không gỡ được"); }
  }

  void grid(String title, List<String> ids, Pick longPick) {
    close();
    GridView g = new GridView(this);
    g.setNumColumns(4);
    g.setVerticalSpacing(home.dp(16));
    g.setPadding(8, home.dp(16), 8, home.dp(16));
    g.setAdapter(new BaseAdapter() {
      public int getCount() { return ids.size(); }
      public Object getItem(int i) { return ids.get(i); }
      public long getItemId(int i) { return i; }
      public View getView(int i, View v, ViewGroup p) {
        TextView t = v != null ? (TextView) v : new TextView(MainActivity.this);
        App a = apps.get(ids.get(i));
        Drawable d = a.icon.getConstantState() != null ? a.icon.getConstantState().newDrawable() : a.icon;
        d.setBounds(0, 0, home.dp(48), home.dp(48));
        t.setCompoundDrawables(null, d, null, null);
        t.setText(a.label);
        t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(12);
        return t;
      }
    });
    g.setOnItemClickListener((p, v, i, l) -> launch(ids.get(i)));
    g.setOnItemLongClickListener((p, v, i, l) -> { longPick.on(ids.get(i)); return true; });
    panel = new AlertDialog.Builder(this).setTitle(title).setView(g).show();
  }

  void drawer() {
    grid("Tất cả ứng dụng", sorted, id -> menu(new String[]{"Thêm vào màn hình", "Thêm vào dock", "Gỡ cài đặt"},
        () -> { home.addToPage(id); close(); },
        () -> { if (!home.addToDock(id)) toast("Dock đã đủ 4 ứng dụng"); close(); },
        () -> uninstall(id)));
  }

  void lock() {
    if (Build.VERSION.SDK_INT >= 28) {
      if (LockService.me != null) LockService.me.performGlobalAction(8); // khóa màn hình
      else {
        toast("Hãy bật quyền Trợ năng cho Lite Launcher");
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
      }
    } else {
      DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
      ComponentName admin = new ComponentName(this, Admin.class);
      if (dpm.isAdminActive(admin)) dpm.lockNow();
      else startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
          .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin));
    }
  }
}
