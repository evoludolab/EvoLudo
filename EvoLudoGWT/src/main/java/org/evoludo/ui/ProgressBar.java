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

import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.Style.Display;
import com.google.gwt.user.client.ui.Widget;

/**
 * A non-interactive progress bar backed by the browser's native {@code progress}
 * element. Like {@link Slider}, it uses the browser's native appearance. Its
 * value is a fraction between zero and one and need not increase monotonically.
 * It can also indicate that progress is not yet known.
 * <p>
 * The bar initially shows zero progress and fills the available width. An
 * optional label can be shown to its right. Use {@link #setTitle(String)} or an
 * accessible label to describe what the bar measures.
 *
 * <h2>CSS Style Rules</h2>
 * <dl>
 * <dt>.gwt-ProgressBar</dt>
 * <dd>the widget containing the bar and optional label.</dd>
 * <dt>.gwt-ProgressBar-bar</dt>
 * <dd>the native {@code progress} element.</dd>
 * <dt>.gwt-ProgressBar-label</dt>
 * <dd>the optional label to the right of the bar.</dd>
 * </dl>
 *
 * @author Christoph Hauert
 */
public class ProgressBar extends Widget {

	/**
	 * Native progress element.
	 */
	private final Element bar = Document.get().createElement("progress");

	/**
	 * Container for the optional label and its sizing samples.
	 */
	private final Element label = Document.get().createDivElement();

	/**
	 * Visible label text.
	 */
	private final Element labelText = Document.get().createDivElement();

	/**
	 * Hidden reference texts used to reserve label width.
	 */
	private final Element labelSizes = Document.get().createDivElement();

	/**
	 * Current progress as a fraction of the total, or {@link Double#NaN} when
	 * indeterminate.
	 */
	private double progress;

	/**
	 * Create a progress bar initially showing zero progress.
	 */
	public ProgressBar() {
		setElement(Document.get().createDivElement());
		setStyleName("gwt-ProgressBar");
		setWidth("100%");
		bar.setClassName("gwt-ProgressBar-bar");
		bar.setAttribute("max", "1");
		label.setClassName("gwt-ProgressBar-label");
		label.getStyle().setDisplay(Display.NONE);
		labelSizes.setAttribute("aria-hidden", "true");
		label.appendChild(labelText);
		label.appendChild(labelSizes);
		getElement().appendChild(bar);
		getElement().appendChild(label);
		setProgress(0.0);
	}

	@Override
	public void setTitle(String title) {
		super.setTitle(title);
		bar.setTitle(title);
	}

	/**
	 * Set the progress shown by the bar.
	 *
	 * @param progress the finite fraction completed, from {@code 0.0} to
	 *                 {@code 1.0}, inclusive
	 * @throws IllegalArgumentException if the fraction is not finite or is outside
	 *                                  the supported range
	 */
	public void setProgress(double progress) {
		if (!(progress >= 0.0 && progress <= 1.0))
			throw new IllegalArgumentException("Progress must be finite and between 0 and 1.");
		this.progress = progress;
		bar.setAttribute("value", Double.toString(progress));
	}

	/**
	 * Show that the progress is not yet known.
	 */
	public void setIndeterminate() {
		progress = Double.NaN;
		bar.removeAttribute("value");
	}

	/**
	 * Get the current progress.
	 *
	 * @return the fraction completed, from {@code 0.0} to {@code 1.0}, or
	 *         {@link Double#NaN} if indeterminate
	 */
	public double getProgress() {
		return progress;
	}

	/**
	 * Set the text displayed to the right of the bar.
	 *
	 * @param text the label, or {@code null} or empty to hide it
	 */
	public void setLabel(String text) {
		boolean visible = text != null && !text.isEmpty();
		labelText.setInnerText(visible ? text : "");
		label.getStyle().setDisplay(visible ? Display.BLOCK : Display.NONE);
		if (visible)
			addStyleName("gwt-ProgressBar-labeled");
		else
			removeStyleName("gwt-ProgressBar-labeled");
	}

	/**
	 * Reserve enough label width for each reference text. The visible label can
	 * still grow beyond these samples if needed.
	 *
	 * @param samples reference texts, or no arguments to remove the reservation
	 * @throws IllegalArgumentException if the array or any sample is {@code null}
	 */
	public void setLabelSizeSamples(String... samples) {
		if (samples == null)
			throw new IllegalArgumentException("Label size samples must not be null.");
		for (String sample : samples)
			if (sample == null)
				throw new IllegalArgumentException("Label size samples must not be null.");
		labelSizes.setInnerText("");
		for (String sample : samples) {
			Element sizer = Document.get().createDivElement();
			sizer.setClassName("gwt-ProgressBar-label-sizer");
			sizer.setInnerText(sample);
			labelSizes.appendChild(sizer);
		}
	}
}
