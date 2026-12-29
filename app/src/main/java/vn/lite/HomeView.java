package vn.lite;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.text.format.DateFormat;
import android.view.*;
import java.util.*;

// Ô: "" = trống, "id" = ứng dụng, "id|id" = thư mục. Mã vị trí: 0-19 lưới, 100 nút app, 101-104 dock.
class HomeView extends View {
  final MainActivity a;
  final List<String[]> pages = new ArrayList<>();
  final String[] dock = {"", "", "", ""};
  final SharedPreferences prefs;
  final Paint paint = new Paint(1);
  final TextPaint text = new TextPaint(1);
  final int slop;
  float scroll, downX, downY, x, y;
  long downTime, lastTap;
  int page, held = -1, from;
  String value = "";
  boolean swiping, dragging, longDone, flipping;
  ValueAnimator anim;
  final Map<String, Bitmap> cache = new HashMap<>();

  HomeView(MainActivity c) {
    super(c);
    a = c;
    setFocusable(false);
    if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
    slop = ViewConfiguration.get(c).getScaledTouchSlop();
    prefs = c.getSharedPreferences("home", 0);
    String saved = prefs.getString("p", null);
    if (saved != null) for (String s : saved.split("\n")) {
      addPage();
      String[] old = s.split(";", -1);
      System.arraycopy(old, 0, pages.get(pages.size() - 1), 0, Math.min(24, old.length));
    }
    if (pages.isEmpty()) addPage();
    String[] d = prefs.getString("d", ";;;").split(";", -1);
    System.arraycopy(d, 0, dock, 0, 4);
    text.setColor(Color.WHITE);
    text.setTextAlign(Paint.Align.CENTER);
    text.setShadowLayer(4, 0, 1, Color.BLACK);
  }
  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }
  void addPage() { String[] p = new String[24]; Arrays.fill(p, ""); pages.add(p); }
  // Trang đầu: ô 0-3 thuộc về đồng hồ, chuyển app đang ở đó sang chỗ trống
  void freeClockRow() {
    for (int i = 0; i < 24; i++) {
      if (i >= 4 && i < 20) continue;
      String v = pages.get(0)[i];
      if (v.isEmpty()) continue;
      pages.get(0)[i] = "";
      place(v, 0);
    }
  }
  int place(String v, int start) {
    for (int n = start; ; n++) {
      if (n == pages.size()) addPage();
      for (int i = n == 0 ? 4 : 0; i < (n == 0 ? 20 : 24); i++) if (pages.get(n)[i].isEmpty()) { pages.get(n)[i] = v; return n; }
    }
  }
  void save() {
    freeClockRow();
    StringBuilder s = new StringBuilder();
    for (String[] p : pages) s.append(TextUtils.join(";", p)).append('\n');
    prefs.edit().putString("p", s.toString()).putString("d", TextUtils.join(";", dock)).apply();
    invalidate();
  }
  String clean(String v) {
    List<String> keep = new ArrayList<>();
    for (String id : v.split("\\|")) if (a.apps.containsKey(id)) keep.add(id);
    return TextUtils.join("|", keep);
  }
  void ready() {
    if (a.apps.isEmpty()) return;
    cache.clear();
    for (String[] p : pages) for (int i = 0; i < 24; i++) p[i] = clean(p[i]);
    for (int i = 0; i < 4; i++) dock[i] = clean(dock[i]);
    if (!prefs.contains("p")) for (int i = 0; i < Math.min(12, a.sorted.size()); i++) pages.get(0)[i + 4] = a.sorted.get(i);
    save();
  }
  void addToPage(String id) { int n = place(id, page); save(); goTo(n); }
  boolean addToDock(String id) {
    for (int i = 0; i < 4; i++) if (dock[i].isEmpty()) { dock[i] = id; save(); return true; }
    return false;
  }
  String get(int c) { return c > 100 ? dock[c - 101] : pages.get(page)[c]; }
  void set(int p, int c, String v) { if (c > 100) dock[c - 101] = v; else pages.get(p)[c] = v; }

  float top() { return dp(112); }
  float cellH() { return (getHeight() - getPaddingTop() - getPaddingBottom() - top() - dp(104)) / 5f; }
  float rowTop(int p) { return p == 0 ? top() : dp(8); }
  float rowH(int p) { return p == 0 ? cellH() : (cellH() * 5 + top() - dp(8)) / 6; }
  int rows(int p) { return p == 0 ? 5 : 6; }
  int hit(float px, float py) {
    py -= getPaddingTop();
    float dockTop = getHeight() - getPaddingTop() - getPaddingBottom() - dp(88);
    if (py >= dockTop) return 100 + Math.max(0, Math.min(4, (int) (px * 5 / getWidth())));
    if (py < rowTop(page) + (page == 0 ? cellH() : 0) || py >= rowTop(page) + rows(page) * rowH(page)) return -1;
    return (int) ((py - rowTop(page)) / rowH(page)) * 4 + Math.max(0, Math.min(3, (int) (px * 4 / getWidth())));
  }

  void icon(Canvas c, String v, float cx, float cy, int size) {
    if (v.isEmpty()) return;
    String[] ids = v.split("\\|");
    int h = size / 2;
    if (ids.length == 1) {
      paint.setColor(Color.WHITE);
      MainActivity.App app = a.apps.get(v);
      if (app == null) return;
      String key = v + "@" + size;
      Bitmap b = cache.get(key);
      if (b == null) {
        b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        app.icon.setBounds(0, 0, size, size);
        app.icon.draw(new Canvas(b));
        cache.put(key, b);
      }
      c.drawBitmap(b, cx - size / 2f, cy - size / 2f, paint);
    } else {
      paint.setColor(0x66FFFFFF);
      c.drawRoundRect(new RectF(cx - h, cy - h, cx + h, cy + h), size / 4f, size / 4f, paint);
      for (int i = 0; i < Math.min(4, ids.length); i++)
        icon(c, ids[i], cx + (i % 2 == 0 ? -1 : 1) * size * .21f, cy + (i < 2 ? -1 : 1) * size * .21f, (int) (size * .38f));
    }
  }

  protected void onDraw(Canvas c) {
    int w = getWidth(), size = (int) (1.1f * Math.min(dp(54), Math.min(w / 4f * .65f, Math.min(cellH(), rowH(1)) * .65f)));
    c.translate(0, getPaddingTop());
    float ch = cellH();
    for (int p = 0; p < pages.size(); p++) {
      float off = (p - scroll) * w;
      if (Math.abs(off) >= w) continue;
      if (p == 0) {
        Date now = new Date();
        float area = top() + ch, big = Math.min(w * .28f, area * .5f);
        paint.setColor(0x55000000);
        c.drawRoundRect(new RectF(off + dp(12), dp(8), off + w - dp(12), area - dp(8)), dp(24), dp(24), paint);
        text.setTextSize(big);
        c.drawText(DateFormat.getTimeFormat(a).format(now), off + w / 2f, area * .57f, text);
        text.setTextSize(dp(20));
        c.drawText(DateFormat.format("EEEE, dd/MM/yyyy", now).toString(), off + w / 2f, area * .57f + dp(40), text);
      }
      text.setTextSize(dp(12));
      for (int i = 0; i < rows(p) * 4; i++) {
        String v = pages.get(p)[i];
        if (v.isEmpty()) continue;
        float cx = off + (i % 4 + .5f) * w / 4, cy = rowTop(p) + (i / 4) * rowH(p) + rowH(p) / 2 - dp(8);
        icon(c, v, cx, cy, size);
        MainActivity.App app = a.apps.get(v);
        String label = v.contains("|") ? "Thư mục" : app == null ? "" : app.label;
        c.drawText(TextUtils.ellipsize(label, text, w / 4f - dp(8), TextUtils.TruncateAt.END).toString(),
            cx, cy + size / 2f + dp(15), text);
      }
    }
    float bottom = getHeight() - getPaddingTop() - getPaddingBottom();
    for (int p = 0; p < pages.size(); p++) {
      paint.setColor(p == page ? Color.WHITE : 0x66FFFFFF);
      c.drawCircle(w / 2f + (p - (pages.size() - 1) / 2f) * dp(12), bottom - dp(96), dp(3), paint);
    }
    paint.setColor(0x55000000);
    c.drawRoundRect(new RectF(dp(8), bottom - dp(84), w - dp(8), bottom - dp(8)), dp(24), dp(24), paint);
    float dy = bottom - dp(46);
    paint.setColor(Color.WHITE);
    for (int i = 0; i < 9; i++) c.drawCircle(w / 10f + (i % 3 - 1) * dp(11), dy + (i / 3 - 1) * dp(11), dp(3.5f), paint);
    for (int i = 0; i < 4; i++) icon(c, dock[i], (i + 1.5f) * w / 5, dy, size);
    if (dragging) icon(c, value, x, y - getPaddingTop(), (int) (size * 1.2f));
  }

  void goTo(int p) {
    page = Math.max(0, Math.min(pages.size() - 1, p));
    if (anim != null) anim.cancel();
    anim = ValueAnimator.ofFloat(scroll, page);
    anim.setDuration(220);
    anim.setInterpolator(new android.view.animation.DecelerateInterpolator());
    anim.addUpdateListener(v -> { scroll = (float) v.getAnimatedValue(); invalidate(); });
    anim.start();
  }

  final Runnable longPress = () -> {
    longDone = true;
    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    int h = hit(downX, downY);
    if (h >= 0 && h != 100 && !get(h).isEmpty()) { held = h; from = page; value = get(h); }
    else options();
  };
  final Runnable flip = () -> { flipping = false; goTo(page + (x < getWidth() / 2 ? -1 : 1)); };

  public boolean onTouchEvent(MotionEvent e) {
    x = e.getX(); y = e.getY();
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = x; downY = y; downTime = e.getEventTime();
        swiping = dragging = longDone = false; held = -1;
        postDelayed(longPress, 400);
        break;
      case MotionEvent.ACTION_MOVE:
        boolean moved = Math.hypot(x - downX, y - downY) > slop;
        if (held >= 0) {
          if (!dragging && moved) { dragging = true; set(from, held, ""); }
          boolean edge = dragging && (x < dp(28) || x > getWidth() - dp(28));
          if (edge && !flipping) { flipping = true; postDelayed(flip, 600); }
          if (!edge) { flipping = false; removeCallbacks(flip); }
        } else if (!longDone && moved) {
          removeCallbacks(longPress);
          swiping = true;
          if (anim != null) anim.cancel();
          scroll = Math.max(0, Math.min(pages.size() - 1, page - (x - downX) / getWidth()));
        }
        invalidate();
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        removeCallbacks(longPress); removeCallbacks(flip); flipping = false;
        boolean cancel = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
        if (dragging) drop(cancel ? -1 : hit(x, y));
        else if (held >= 0) { if (!cancel) itemMenu(held); }
        else if (swiping) {
          float dx = x - downX;
          boolean far = Math.abs(dx) > getWidth() * .2f || Math.abs(dx) / (e.getEventTime() - downTime + 1) > dp(1) * .5f;
          goTo(far ? page + (dx < 0 ? 1 : -1) : page);
        } else if (!longDone && !cancel) tap(e.getEventTime());
        dragging = false; held = -1;
        invalidate();
    }
    return true;
  }

  void tap(long time) {
    int h = hit(x, y);
    if (h == 100) a.drawer();
    else if (h >= 0 && !get(h).isEmpty()) {
      if (get(h).contains("|")) folder(h); else a.launch(get(h));
    } else if (time - lastTap < 300) { lastTap = 0; a.lock(); }
    else lastTap = time;
  }

  void drop(int t) {
    boolean isFolder = value.contains("|");
    if (t < 0 || t == 100 || (t > 100 && isFolder)) set(from, held, value);
    else {
      String cur = get(t);
      if (cur.isEmpty()) set(page, t, value);
      else if (t > 100) {
        // đổi chỗ trong dock hoặc giữa dock và lưới
        set(from, held, cur); set(page, t, value);
      } else set(page, t, cur + "|" + value);
    }
    save();
  }

  void itemMenu(int h) {
    String v = get(h);
    int p = page;
    Runnable remove = () -> { set(p, h, ""); save(); };
    if (v.contains("|")) a.menu(new String[]{"Xóa thư mục khỏi trang"}, remove);
    else a.menu(new String[]{"Gỡ cài đặt", "Xóa khỏi màn hình"}, () -> a.uninstall(v), remove);
  }

  void folder(int h) {
    int p = page;
    a.grid("Thư mục", new ArrayList<>(Arrays.asList(get(h).split("\\|"))), id ->
        a.menu(new String[]{"Đưa ra ngoài", "Gỡ cài đặt"}, () -> {
          List<String> l = new ArrayList<>(Arrays.asList(pages.get(p)[h].split("\\|")));
          l.remove(id);
          pages.get(p)[h] = TextUtils.join("|", l);
          addToPage(id);
          a.close();
        }, () -> a.uninstall(id)));
  }

  void options() {
    a.menu(new String[]{"Thêm trang", "Xóa trang này", "Thay hình nền"},
        () -> { addPage(); save(); goTo(pages.size() - 1); },
        () -> {
          if (pages.size() == 1) { a.toast("Cần giữ lại ít nhất 1 trang"); return; }
          new AlertDialog.Builder(a).setMessage("Xóa trang này? Ứng dụng vẫn còn trong danh sách.")
              .setPositiveButton("Xóa", (d, i) -> { pages.remove(page); save(); goTo(page); })
              .setNegativeButton("Hủy", null).show();
        },
        () -> a.menu(new String[]{"Ảnh trong máy", "Hình nền có sẵn"}, a::pickPhoto,
            () -> a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Chọn hình nền"))));
  }
}
