package vn.lite;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
public class LockService extends AccessibilityService {
  static LockService me;
  protected void onServiceConnected() { me = this; }
  public boolean onUnbind(android.content.Intent i) { me = null; return false; }
  public void onAccessibilityEvent(AccessibilityEvent e) {}
  public void onInterrupt() {}
}
