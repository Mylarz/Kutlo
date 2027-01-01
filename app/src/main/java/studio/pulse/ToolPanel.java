package studio.pulse;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

// Inline replacement for the editor timeline or the projects page. No extra window.
final class ToolPanel {
  interface Pick {
    void choose(ToolPanel panel, int index);
  }

  final Editor e;
  final LinearLayout page, content, header;
  final TextView title, message;
  final Map<Integer, TextView> actions = new HashMap<>();
  final ScrollView scroller;
  boolean hideTransport, home, cancelable = true, expanded;
  Runnable cancelled, closed;

  ToolPanel(Editor owner) {
    e = owner;
    page = column();
    content = column();
    header = e.row();
    page.setBackgroundColor(Editor.bg);
    header.setBackgroundColor(Editor.panel);
    header.setPadding(e.d(5), 0, e.d(7), 0);
    TextView previous = e.button(header, "", this::cancel);
    e.icon(previous, "Back", Editor.mint);
    previous.setContentDescription("Back to workspace");
    title = label("", 16, -1);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setSingleLine();
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    title.setGravity(Gravity.CENTER_VERTICAL);
    e.flex(header, title);
    page.addView(header, -1, e.d(50));
    scroller = new ScrollView(e);
    scroller.setFillViewport(false);
    content.setPadding(e.d(10), e.d(8), e.d(10), e.d(16));
    scroller.addView(content);
    page.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
    message = label("", 13, 0xffbfc3cc);
    message.setVisibility(View.GONE);
    message.setPadding(e.d(9), e.d(4), e.d(9), e.d(10));
    content.addView(message);
  }

  LinearLayout column() {
    LinearLayout box = new LinearLayout(e);
    box.setOrientation(1);
    return box;
  }

  TextView label(String name, int size, int color) {
    TextView t = new TextView(e);
    t.setText(name);
    t.setTextSize(size);
    t.setTextColor(color);
    return t;
  }

  ToolPanel setTitle(String name) {
    title.setText(name);
    return this;
  }

  ToolPanel setMessage(String note) {
    message.setText(note);
    message.setVisibility(View.VISIBLE);
    return this;
  }

  ToolPanel setView(View v) {
    if (v instanceof ScrollView) {
      ScrollView outer = (ScrollView) v;
      v = outer.getChildAt(0);
      outer.removeView(v);
    }
    content.addView(v, -1, -2);
    return this;
  }

  ToolPanel setCancelable(boolean flag) {
    cancelable = flag;
    header.getChildAt(0).setVisibility(flag ? View.VISIBLE : View.GONE);
    return this;
  }

  ToolPanel action(int id, String name, Pick pick) {
    if (id == -2
        && cancelable
        && ("Cancel".equals(name) || "Close".equals(name) || "Done".equals(name))) {
      if (pick != null) cancelled = () -> pick.choose(this, id);
      return this;
    }
    TextView v = e.button(header, name, () -> {});
    actions.put(id, v);
    v.setTextSize(13);
    v.setPadding(e.d(9), 0, e.d(9), 0);
    v.setLayoutParams(new LinearLayout.LayoutParams(-2, e.d(36)));
    if (id == -1) e.accent(v);
    else v.setTextColor(id == -2 || "Remove".equals(name) ? 0xffff998b : Editor.mint);
    v.setOnClickListener(
        z -> {
          if (cancelable) dismiss();
          else v.setEnabled(false);
          if (pick != null) pick.choose(this, id);
        });
    return this;
  }

  ToolPanel setNegativeButton(String name, Pick pick) {
    return action(-2, name, pick);
  }

  ToolPanel setPositiveButton(String name, Pick pick) {
    return action(-1, name, pick);
  }

  ToolPanel setNeutralButton(String name, Pick pick) {
    return action(-3, name, pick);
  }

  TextView getButton(int id) {
    return actions.get(id);
  }

  ToolPanel setItems(String[] names, Pick pick) {
    return items(names, pick, false);
  }

  ToolPanel setGrid(String[] names, Pick pick) {
    android.content.res.Configuration config = e.getResources().getConfiguration();
    return items(names, pick, config.screenWidthDp >= 360 * Math.max(1, config.fontScale));
  }

  ToolPanel items(String[] names, Pick pick, boolean grid) {
    LinearLayout parent = content;
    for (int j = 0; j < names.length; j++) {
      int i = j;
      String name = names[i];
      if (grid && i % 2 == 0) {
        parent = e.row();
        content.addView(parent, -1, -2);
      }
      TextView v =
          e.button(
              parent,
              name,
              () -> {
                dismiss();
                pick.choose(this, i);
              });
      v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      v.setTypeface(Typeface.create("sans-serif-medium", 0));
      int color =
          name.startsWith("Delete") || name.startsWith("Remove")
              ? 0xffff998b
              : name.startsWith("✓") ? Editor.mint : 0xfff5f5f3;
      v.setTextColor(color);
      if (!grid)
        v.setCompoundDrawables(null, null, new Glyph("Forward", 0xff979da5, e.d(16)), null);
      v.setBackground(
          new RippleDrawable(
              android.content.res.ColorStateList.valueOf(0x33ffffff),
              e.projects.card(Editor.panel),
              null));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
      if (grid) {
        lp.width = 0;
        lp.weight = 1;
        lp.setMargins(e.d(5), 0, e.d(5), 0);
      }
      lp.bottomMargin = e.d(10);
      v.setPadding(e.d(16), e.d(13), e.d(16), e.d(13));
      v.setCompoundDrawablePadding(e.d(10));
      v.setMinHeight(e.d(grid ? 66 : 56));
      v.setLayoutParams(lp);
    }
    return this;
  }

  ToolPanel setSingleChoiceItems(String[] names, int index, Pick pick) {
    RadioGroup options = new RadioGroup(e);
    for (int i = 0; i < names.length; i++) {
      RadioButton v = new RadioButton(e);
      v.setId(View.generateViewId());
      v.setText(names[i]);
      v.setChecked(i == index);
      int j = i;
      Projects.press(v);
      v.setOnClickListener(a -> pick.choose(this, j));
      options.addView(v, -1, e.d(48));
    }
    content.addView(options);
    return this;
  }

  static View choices(Editor e, String[] names, int[] selected, int slot) {
    HorizontalScrollView scroll = new HorizontalScrollView(e);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout rail = e.row();
    scroll.addView(rail);
    Runnable paint =
        () -> {
          for (int j = 0; j < rail.getChildCount(); j++) {
            TextView v = (TextView) rail.getChildAt(j);
            boolean on = j == selected[slot];
            if (on && !v.isSelected() && v.isLaidOut()) Projects.enter(v, -e.d(2), 0, 125);
            v.setSelected(on);
            v.setTextColor(on ? Editor.mint : 0xffd0d4da);
            v.setBackground(e.projects.card(on ? 0xff304840 : Editor.panel));
          }
        };
    for (int j = 0; j < names.length; j++) {
      int i = j;
      TextView v =
          e.button(
              rail,
              names[i],
              () -> {
                selected[slot] = i;
                paint.run();
              });
      v.setTextSize(13);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, e.d(40));
      lp.rightMargin = e.d(5);
      v.setLayoutParams(lp);
    }
    paint.run();
    scroll.post(
        () -> scroll.scrollTo(Math.max(0, rail.getChildAt(selected[slot]).getLeft() - e.d(10)), 0));
    return scroll;
  }

  boolean isShowing() {
    return e.active == this;
  }

  void cancel() {
    if (!cancelable) return;
    dismiss();
    if (cancelled != null) cancelled.run();
  }

  void dismiss() {
    if (!isShowing()) return;
    e.active = null;
    ((InputMethodManager) e.getSystemService(Context.INPUT_METHOD_SERVICE))
        .hideSoftInputFromWindow(page.getWindowToken(), 0);
    Projects.leave(page, e.d(home ? 18 : 32));
    if (home) {
      e.projects.setVisibility(View.VISIBLE);
      e.projects.requestApplyInsets();
      e.projects.visibleCovers();
    } else {
      e.timeline.setVisibility(expanded ? View.GONE : View.VISIBLE);
      e.dockScroll.setVisibility(expanded ? View.GONE : View.VISIBLE);
      e.expand.setVisibility(View.VISIBLE);
      e.top.setVisibility(View.VISIBLE);
      e.transport.setVisibility(View.VISIBLE);
      if (!expanded) {
        Projects.enter(e.timeline, e.d(10), 0, 170);
        Projects.enter(e.dockScroll, e.d(10), 0, 170);
      }
      Projects.enter(e.top, -e.d(8), 0, 170);
      e.overlay.invalidate();
    }
    if (closed != null) closed.run();
  }

  ToolPanel show() {
    if (e.active != null) e.active.dismiss();
    home = e.projects.getVisibility() == View.VISIBLE;
    e.active = this;
    if (home) {
      e.projects.setVisibility(View.INVISIBLE);
      page.setOnApplyWindowInsetsListener(
          (v, i) -> {
            v.setPadding(
                i.getSystemWindowInsetLeft(),
                i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),
                i.getSystemWindowInsetBottom());
            return i;
          });
      e.shell.addView(page, -1, -1);
      page.requestApplyInsets();
    } else {
      expanded = e.wide;
      e.expand.setVisibility(View.INVISIBLE);
      e.timeline.setVisibility(View.GONE);
      e.dockScroll.setVisibility(View.GONE);
      e.top.setVisibility(View.GONE);
      boolean exclusive =
          !cancelable || e.selected != null && e.selected.take != null || hideTransport;
      if (exclusive) e.transport.setVisibility(View.GONE);
      int height = e.getResources().getConfiguration().screenHeightDp;
      int size =
          exclusive && !hideTransport ? 260 : Math.min(385, Math.max(240, (int) (height * .45f)));
      if (height < 550) size = Math.min(size, (int) (height * .55f));
      e.root.addView(page, -1, e.d(size));
    }
    Projects.enter(page, e.d(home ? 20 : 34), 0, 220);
    for (int i = 1; i < Math.min(content.getChildCount(), 6); i++)
      Projects.enter(content.getChildAt(i), e.d(7), i * 14L, 165);
    return this;
  }
}
