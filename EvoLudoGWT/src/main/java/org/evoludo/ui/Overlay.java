//
// EvoLudo Project
//
// Copyright 2010-2026 Christoph Hauert
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//	http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// For publications in any form, you are kindly requested to attribute the
// author and project as follows:
//
//	Hauert, Christoph (<year>) EvoLudo Project, https://www.evoludo.org
//			(doi: 10.5281/zenodo.14591549 [, <version>])
//
//	<year>:    year of release (or download), and
//	<version>: optional version number (as reported in output header
//			or GUI console) to simplify replication of reported results.
//
// The formatting may be adjusted to comply with publisher requirements.
//

package org.evoludo.ui;

import java.util.Iterator;

import com.google.gwt.dom.client.Element;
import com.google.gwt.safehtml.shared.SafeHtml;
import com.google.gwt.safehtml.shared.SafeHtmlBuilder;
import com.google.gwt.user.client.Timer;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.HasWidgets;
import com.google.gwt.user.client.ui.IsWidget;
import com.google.gwt.user.client.ui.Widget;

/**
 * Overlay extension to GWT's user interface.
 * <p>
 * A small box with transient feedback that floats, centered, on top of its
 * parent: the content underneath remains visible, and pointer events outside
 * the box pass through to the parent. Unlike the {@link Tooltip} and the
 * {@link ContextMenu} each parent owns its own overlay, i.e. there is no shared
 * instance. Add the overlay to a positioned parent, e.g. with
 * {@link com.google.gwt.user.client.ui.AbsolutePanel#add(com.google.gwt.user.client.ui.Widget)}.
 * The overlay is hidden until it is shown. Widgets added to the overlay appear
 * below the message and retain their own visibility when the overlay is shown
 * or hidden. Adding, removing, clearing, and iterating over widgets do not
 * affect the message. Showing the overlay requires non-empty message text.
 * The box receives pointer events without passing them to its parent, so
 * widgets inside the box can handle their own events.
 * 
 * <h2>CSS Style Rules</h2>
 * <dl>
 * <dt>.gwt-Overlay</dt>
 * <dd>the transparent element that covers the parent and centers the box.</dd>
 * <dt>.gwt-Overlay-box</dt>
 * <dd>the box with the text and optional content.</dd>
 * <dt>.gwt-Overlay-menuItem</dt>
 * <dd>a context menu entry referenced in the text, with its keyboard shortcut
 * in the {@code data-key} attribute, see {@link #menuItem(String, String)}.</dd>
 * </dl>
 * 
 * @author Christoph Hauert
 */
public class Overlay extends Composite implements HasWidgets.ForIsWidget {

	/**
	 * The CSS property for the minimum width of the box.
	 */
	private static final String MIN_WIDTH = "minWidth";

	/**
	 * The CSS property for the maximum width of the box.
	 */
	private static final String MAX_WIDTH = "maxWidth";

	/**
	 * The box displaying the text and optional content.
	 */
	private final FlowPanel box = new FlowPanel();

	/**
	 * The text displayed in the box.
	 */
	private final HTML textLabel = new HTML();

	/**
	 * Caller-provided widgets displayed below the text.
	 */
	private final FlowPanel content = new FlowPanel();

	/**
	 * The widest width (in pixels) of the box since it was last hidden.
	 */
	private int minWidth = 0;

	/**
	 * Timer to hide the overlay automatically after the requested duration.
	 */
	private final Timer hideTimer = new Timer() {
		@Override
		public void run() {
			hide();
		}
	};

	/**
	 * Create a new overlay, which is initially hidden.
	 */
	public Overlay() {
		FlowPanel panel = new FlowPanel();
		panel.setStyleName("gwt-Overlay");
		box.setStyleName("gwt-Overlay-box");
		box.add(textLabel);
		box.add(content);
		blockPointerEvents(box.getElement());
		box.setVisible(false);
		panel.add(box);
		initWidget(panel);
	}

	/**
	 * Stop pointer-related events at the box while allowing its children to handle
	 * them. Suppress the browser's context menu over the box.
	 *
	 * @param element the box element
	 */
	private native void blockPointerEvents(Element element) /*-{
		var types = [ "pointerdown", "pointerup", "pointermove", "pointercancel",
			"pointerover", "pointerout", "mousedown", "mouseup", "mousemove",
			"mouseover", "mouseout", "click", "dblclick", "auxclick", "contextmenu",
			"wheel", "touchstart", "touchmove", "touchend", "touchcancel" ];
		types.forEach(function(type) {
			element.addEventListener(type, function(event) {
				event.stopPropagation();
				if (event.type === "contextmenu")
					event.preventDefault();
			});
		});
	}-*/;

	/**
	 * Show the overlay with the text {@code text} until it is hidden again. Shows
	 * nothing and hides the overlay if {@code text} is {@code null} or empty.
	 * 
	 * @param text the text to show
	 */
	public void show(String text) {
		show(text, 0);
	}

	/**
	 * Show the overlay with the text {@code text} and hide it again after
	 * {@code duration} milliseconds. A new call replaces the text and restarts or
	 * cancels the pending timeout. Shows nothing and hides the overlay if
	 * {@code text} is {@code null} or empty.
	 * 
	 * @param text     the text to show
	 * @param duration the time in milliseconds after which to hide the overlay or
	 *                 {@code 0} to keep it until hidden explicitly
	 */
	public void show(String text, int duration) {
		hideTimer.cancel();
		if (text == null || text.isEmpty()) {
			box.setVisible(false);
			return;
		}
		if (!isShowing())
			resetMinWidth();
		box.setVisible(true);
		setText(text);
		if (duration > 0)
			hideTimer.schedule(duration);
	}

	/**
	 * Show the overlay with the formatted text {@code html} and hide it again
	 * after {@code duration} milliseconds. Otherwise the same as
	 * {@link #show(String, int)}.
	 *
	 * @param html     the formatted text to show
	 * @param duration the time in milliseconds after which to hide the overlay or
	 *                 {@code 0} to keep it until hidden explicitly
	 * @see #menuItem(String, String)
	 */
	public void show(SafeHtml html, int duration) {
		hideTimer.cancel();
		if (html == null || html.asString().isEmpty()) {
			box.setVisible(false);
			return;
		}
		if (!isShowing())
			resetMinWidth();
		box.setVisible(true);
		textLabel.setHTML(html);
		growMinWidth();
		if (duration > 0)
			hideTimer.schedule(duration);
	}

	/**
	 * Format a reference to a context menu entry for the text of the overlay,
	 * styled like the entry in the context menu including its keyboard shortcut.
	 *
	 * @param label the label of the menu entry
	 * @param key   the keyboard shortcut of the menu entry
	 * @return the formatted menu entry
	 */
	public static SafeHtml menuItem(String label, String key) {
		return new SafeHtmlBuilder().appendHtmlConstant("<span class=\"gwt-Overlay-menuItem\" data-key=\"")
				.appendEscaped(key).appendHtmlConstant("\">").appendEscaped(label).appendHtmlConstant("</span>")
				.toSafeHtml();
	}

	/**
	 * Update the text of the overlay, if it is showing. Does not show a hidden
	 * overlay and leaves a pending timeout untouched. Hides the overlay if
	 * {@code text} is {@code null} or empty.
	 * 
	 * @param text the new text
	 */
	public void update(String text) {
		if (!isShowing())
			return;
		if (text == null || text.isEmpty())
			hide();
		else
			setText(text);
	}

	/**
	 * Set the text and let the box only grow while it is showing, so that changing
	 * numbers do not make its width jitter.
	 *
	 * @param text the text to display
	 */
	private void setText(String text) {
		textLabel.setText(text);
		growMinWidth();
	}

	/**
	 * Let the box only grow while it is showing.
	 */
	private void growMinWidth() {
		int width = box.getElement().getOffsetWidth();
		if (width > minWidth) {
			minWidth = width;
			box.getElement().getStyle().setProperty(MIN_WIDTH, width + "px");
		}
	}

	/**
	 * Forget the widest width seen so far.
	 */
	private void resetMinWidth() {
		minWidth = 0;
		box.getElement().getStyle().clearProperty(MIN_WIDTH);
	}

	/**
	 * Hide the overlay and cancel any pending timeout.
	 */
	public void hide() {
		hideTimer.cancel();
		box.setVisible(false);
		resetMinWidth();
	}

	@Override
	public void add(Widget widget) {
		content.add(widget);
	}

	@Override
	public void add(IsWidget widget) {
		content.add(widget);
	}

	@Override
	public boolean remove(Widget widget) {
		return content.remove(widget);
	}

	@Override
	public boolean remove(IsWidget widget) {
		return content.remove(widget);
	}

	@Override
	public void clear() {
		content.clear();
	}

	@Override
	public Iterator<Widget> iterator() {
		return content.iterator();
	}

	/**
	 * Set the maximum width of the box. The box sizes with its content up to this
	 * width, and its retained minimum width is reduced if necessary.
	 *
	 * @param width the maximum width in pixels, or {@code 0} or less to restore
	 *              the default
	 */
	public void setMaxBoxWidth(int width) {
		if (width > 0) {
			box.getElement().getStyle().setProperty(MAX_WIDTH, width + "px");
			if (minWidth > width) {
				minWidth = width;
				box.getElement().getStyle().setProperty(MIN_WIDTH, width + "px");
			}
		} else
			box.getElement().getStyle().clearProperty(MAX_WIDTH);
	}

	/**
	 * Check whether the overlay is showing.
	 * 
	 * @return {@code true} if the overlay is showing
	 */
	public boolean isShowing() {
		return box.isVisible();
	}

	@Override
	protected void onUnload() {
		hideTimer.cancel();
		super.onUnload();
	}
}
