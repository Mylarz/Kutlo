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
  int preferredHeight;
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
    title.setAutoSizeTextTypeUniformWithConfiguration(12, 19, 1, 1);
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
    v.setMaxWidth(e.d(150));
    v.setSingleLine();
    v.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, 1);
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
      v.setMinHeight(e.d(48));
      options.addView(v, -1, -2);
    }
    content.addView(options);
    return this;
  }

  // Animate both edges from their current positions so quick changes remain continuous.
  static final class ChoiceRail extends LinearLayout {
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    int current;
    android.animation.ValueAnimator slide;

    ChoiceRail(Editor e, int selected) {
      super(e);
      current = selected;
      setGravity(Gravity.CENTER_VERTICAL);
      setBackground(e.projects.card(Editor.panel));
      setWillNotDraw(false);
      fill.setColor(0xff304840);
    }

    void select(int next) {
      boolean move = current != next && isLaidOut() && Projects.motion();
      current = next;
      for (int j = 0; j < getChildCount(); j++) {
        TextView item = (TextView) getChildAt(j);
        item.setSelected(j == next);
        item.setTextColor(j == next ? Editor.mint : 0xffd0d4da);
      }
      if (!isLaidOut()) return;
      if (slide != null) slide.cancel();
      View item = getChildAt(next);
      if (!move) {
        rect.set(item.getLeft(), item.getTop(), item.getRight(), item.getBottom());
        invalidate();
        return;
      }
      float left = rect.left, right = rect.right;
      slide = android.animation.ValueAnimator.ofFloat(0, 1);
      slide.setDuration(385);
      slide.setInterpolator(Projects.spring);
      slide.addUpdateListener(
          a -> {
            float f = (float) a.getAnimatedValue();
            rect.left = left + (item.getLeft() - left) * f;
            rect.right = right + (item.getRight() - right) * f;
            invalidate();
          });
      slide.start();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
      super.onLayout(changed, l, t, r, b);
      View item = getChildAt(current);
      if (item != null && (slide == null || !slide.isRunning())) {
        rect.set(item.getLeft(), item.getTop(), item.getRight(), item.getBottom());
      }
    }

    @Override
    protected void onDraw(Canvas c) {
      super.onDraw(c);
      c.drawRoundRect(rect, rect.height() * .48f, rect.height() * .48f, fill);
    }

    @Override
    protected void onDetachedFromWindow() {
      if (slide != null) slide.cancel();
      super.onDetachedFromWindow();
    }
  }

  static View choices(Editor e, String[] names, int[] selected, int slot) {
    HorizontalScrollView scroll = new HorizontalScrollView(e);
    scroll.setHorizontalScrollBarEnabled(false);
    ChoiceRail rail = new ChoiceRail(e, selected[slot]);
    scroll.addView(rail);
    for (int j = 0; j < names.length; j++) {
      int i = j;
      TextView v =
          e.button(
              rail,
              names[i],
              () -> {
                selected[slot] = i;
                rail.select(i);
                View item = rail.getChildAt(i);
                scroll.smoothScrollTo(
                    Math.max(0, item.getLeft() - (scroll.getWidth() - item.getWidth()) / 2), 0);
              });
      v.setBackground(null);
      v.setTextSize(13);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, e.d(40));
      lp.rightMargin = e.d(5);
      v.setLayoutParams(lp);
    }
    rail.select(selected[slot]);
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
    Projects.leave(page, home);
    if (home) {
      e.projects.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
      depth(0, true);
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

  void depth(float amount, boolean animate) {
    if (!home) return;
    View base = e.projects;
    base.animate().cancel();
    float shift = -amount * base.getWidth() * .16f, scale = 1 - .045f * amount;
    if (animate && Projects.motion()) {
      base.animate()
          .translationX(shift)
          .scaleX(scale)
          .scaleY(scale)
          .alpha(1 - .36f * amount)
          .setDuration(395)
          .setInterpolator(Projects.spring)
          .start();
    } else {
      base.setTranslationX(shift);
      base.setScaleX(scale);
      base.setScaleY(scale);
      base.setAlpha(1 - .36f * amount);
    }
  }

  void dragHeader() {
    if (!home) {
      View handle = new View(e);
      GradientDrawable pill = e.projects.card(0xff80858d);
      handle.setBackground(pill);
      LinearLayout.LayoutParams grip = new LinearLayout.LayoutParams(e.d(38), e.d(4));
      grip.gravity = Gravity.CENTER_HORIZONTAL;
      grip.topMargin = e.d(6);
      grip.bottomMargin = e.d(4);
      LinearLayout gripArea = e.row();
      gripArea.addView(handle, grip);
      page.addView(gripArea, 0, new LinearLayout.LayoutParams(-1, e.d(16)));
    }
    View.OnTouchListener drag =
        new View.OnTouchListener() {
          float origin, last, velocity, offset;
          long previous;
          boolean dragging;

          public boolean onTouch(View view, MotionEvent event) {
            if (!isShowing() || !cancelable) return false;
            int action = event.getActionMasked();
            float point = home ? event.getRawX() : event.getRawY();
            int span = Math.max(1, home ? page.getWidth() : page.getHeight());
            if (action == MotionEvent.ACTION_DOWN) {
              origin = last = point;
              previous = event.getEventTime();
              dragging = false;
              velocity = 0;
              return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
              if (!dragging && point - origin > ViewConfiguration.get(e).getScaledTouchSlop()) {
                page.animate().cancel();
                dragging = true;
                offset = home ? page.getTranslationX() : page.getTranslationY();
              }
              if (dragging) {
                long dt = event.getEventTime() - previous;
                if (dt > 0)
                  velocity =
                      (point - last) * 1000f / dt / e.getResources().getDisplayMetrics().density;
                float travel = Math.max(0, Math.min(span, point - origin + offset));
                if (home) page.setTranslationX(travel);
                else page.setTranslationY(travel);
                page.setAlpha(1 - .28f * travel / span);
                depth(1 - travel / span, false);
              }
              last = point;
              previous = event.getEventTime();
            } else if (dragging
                && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
              dragging = false;
              if (event.getEventTime() - previous > 90) velocity = 0;
              if (action == MotionEvent.ACTION_UP
                  && Motion.dismiss(point - origin, span, velocity)) {
                cancel();
                return true;
              }
              depth(1, true);
              page.animate()
                  .translationX(0)
                  .translationY(0)
                  .alpha(1)
                  .setDuration(385)
                  .setInterpolator(Projects.spring)
                  .start();
            }
            return true;
          }
        };
    header.setOnTouchListener(drag);
    if (!home) page.getChildAt(0).setOnTouchListener(drag);
  }

  ToolPanel show() {
    if (e.active != null) e.active.dismiss();
    e.root.getOverlay().clear();
    e.shell.getOverlay().clear();
    if (actions.size() > 1
        || !actions.isEmpty()
            && e.getResources().getConfiguration().screenWidthDp
                < 380 * e.getResources().getConfiguration().fontScale) {
      LinearLayout buttons = e.row();
      while (header.getChildCount() > 2) {
        TextView item = (TextView) header.getChildAt(2);
        header.removeViewAt(2);
        item.setSingleLine();
        item.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, 1);
        item.setPadding(e.d(4), 0, e.d(4), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, e.d(44), 1);
        lp.setMargins(e.d(3), e.d(4), e.d(3), e.d(4));
        buttons.addView(item, lp);
      }
      page.addView(buttons, 1, new LinearLayout.LayoutParams(-1, -2));
    }
    home = e.projects.getVisibility() == View.VISIBLE;
    e.active = this;
    if (home) {
      e.projects.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
      depth(1, true);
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
      preferredHeight = e.d(size);
      e.root.addView(page, -1, preferredHeight);
    }
    page.setClickable(true);
    if (cancelable) dragHeader();
    if (Projects.motion()) {
      if (home) page.setTranslationX(Math.max(e.shell.getWidth(), e.d(240)));
      else page.setTranslationY(page.getLayoutParams().height * .83f);
      page.setAlpha(.38f);
      page.animate()
          .translationX(0)
          .translationY(0)
          .alpha(1)
          .setDuration(455)
          .setInterpolator(Projects.spring)
          .start();
      for (int i = 1; i < Math.min(content.getChildCount(), 6); i++)
        Projects.enter(content.getChildAt(i), e.d(12), 45 + i * 21L, 185);
    }
    return this;
  }
}
