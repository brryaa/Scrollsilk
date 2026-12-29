package app.scrollsilk.android;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD;
import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN;
import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD;
import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT;
import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT;
import static android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP;

/** Suggests vertical crop edges from the target window's accessibility geometry. */
final class CropSuggestion {
    private static final int MAX_NODES = 80;
    private static final int MAX_DEPTH = 12;
    private static final long SCAN_MS = 180;

    private final Rect available;
    private final long deadline = SystemClock.uptimeMillis() + SCAN_MS;
    private final int minimumHeight;
    private final int edgeTolerance;
    private int nodesLeft = MAX_NODES;
    private Rect viewport;
    private AccessibilityNodeInfo viewportNode;
    private int topBarEnd;
    private int bottomBarStart;

    private CropSuggestion(Rect available, int minimumHeight, int edgeTolerance) {
        this.available = available;
        this.minimumHeight = minimumHeight;
        this.edgeTolerance = edgeTolerance;
        topBarEnd = available.top;
        bottomBarStart = available.bottom;
    }

    static Rect estimate(AccessibilityNodeInfo root, Rect available, int minimumHeight, int edgeTolerance) {
        CropSuggestion scan = new CropSuggestion(available, minimumHeight, edgeTolerance);
        scan.visit(root, 0);
        Rect estimate = new Rect(available);
        if (scan.viewport != null) {
            estimate.top = scan.viewport.top;
            estimate.bottom = scan.viewport.bottom;
        }
        estimate.top = Math.max(estimate.top, scan.topBarEnd);
        estimate.bottom = Math.min(estimate.bottom, scan.bottomBarStart);
        if (estimate.height() < minimumHeight || estimate.height() < available.height() * .58f) {
            return new Rect(available);
        }
        return estimate;
    }

    /** Require positive evidence of reverse-only scrolling before auto-finishing. */
    static boolean reachedEnd(AccessibilityNodeInfo root, Rect crop) {
        CropSuggestion scan = new CropSuggestion(crop, crop.height() / 2, 0);
        scan.visit(root, 0);
        AccessibilityNodeInfo node = scan.viewportNode;
        if (node == null || !node.refresh() || !node.isVisibleToUser() || !node.isScrollable()) return false;
        var actions = node.getActionList();
        return (actions.contains(ACTION_SCROLL_UP) || actions.contains(ACTION_SCROLL_BACKWARD))
                && !actions.contains(ACTION_SCROLL_DOWN) && !actions.contains(ACTION_SCROLL_FORWARD);
    }

    private void visit(AccessibilityNodeInfo node, int depth) {
        if (node == null || !node.isVisibleToUser()) return;
        nodesLeft--;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (!bounds.intersect(available)) return;

        if (bounds.width() >= available.width() * .85f) {
            if (isMainViewport(node, bounds)) {
                if (viewport == null || bounds.height() > viewport.height()
                        || (bounds.height() == viewport.height() && bounds.width() > viewport.width())) {
                    viewport = bounds;
                    viewportNode = node;
                }
                return; // List items belong to the scrollable content, even if labeled as toolbars.
            }
            inspectEdgeBar(node.getClassName(), bounds);
        }

        if (depth >= MAX_DEPTH) return;
        for (int i = 0; i < node.getChildCount() && nodesLeft > 0 && SystemClock.uptimeMillis() < deadline; i++) {
            visit(node.getChild(i), depth + 1);
        }
    }

    private boolean isMainViewport(AccessibilityNodeInfo node, Rect bounds) {
        if (!node.isScrollable() || bounds.height() < Math.max(minimumHeight, available.height() * .58f)
                || !bounds.contains(available.centerX(), available.centerY())
                || bounds.top - available.top > available.height() * .27f
                || available.bottom - bounds.bottom > available.height() * .27f) return false;

        var actions = node.getActionList();
        if (actions.contains(ACTION_SCROLL_UP) || actions.contains(ACTION_SCROLL_DOWN)) return true;
        if (actions.contains(ACTION_SCROLL_LEFT) || actions.contains(ACTION_SCROLL_RIGHT)) return false;

        String type = String.valueOf(node.getClassName());
        return type.endsWith(".ScrollView") || type.endsWith(".NestedScrollView")
                || type.endsWith(".ListView") || type.endsWith(".RecyclerView")
                || type.endsWith(".WebView");
    }

    private void inspectEdgeBar(CharSequence name, Rect bounds) {
        if (bounds.height() > available.height() * .20f) return;
        String type = String.valueOf(name);
        boolean toolbar = type.endsWith(".Toolbar") || type.endsWith(".ActionBar");
        boolean navigation = type.endsWith(".BottomNavigationView") || type.endsWith(".NavigationBarView");
        if (toolbar && bounds.top <= available.top + edgeTolerance) {
            topBarEnd = Math.max(topBarEnd, bounds.bottom);
        } else if (navigation && bounds.bottom >= available.bottom - edgeTolerance) {
            bottomBarStart = Math.min(bottomBarStart, bounds.top);
        }
    }
}
