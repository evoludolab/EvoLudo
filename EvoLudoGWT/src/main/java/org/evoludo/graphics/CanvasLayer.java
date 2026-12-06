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

package org.evoludo.graphics;

import java.util.Arrays;

import org.evoludo.graphics.AbstractGraph.MyContext2d;

import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.dom.client.CanvasElement;
import com.google.gwt.dom.client.Document;

/**
 * Offscreen layer of the same size as the canvas of a graph, which caches the
 * drawing of content that rarely changes, e.g. the links of a network. The
 * layer is drawn onto the canvas of the graph with a single {@code drawImage}
 * call and needs to be redrawn only when its content changes, as signalled by
 * a change of its key, see {@link #isValid(double[], String)}.
 *
 * @author Christoph Hauert
 */
public class CanvasLayer {

	/**
	 * The offscreen canvas holding the layer.
	 */
	private final CanvasElement canvas;

	/**
	 * The graphics context of the layer.
	 */
	private final MyContext2d context;

	/**
	 * The numerical part of the key of the current content, or {@code null} if
	 * the layer holds no valid content.
	 */
	private double[] key;

	/**
	 * The textual part of the key of the current content, e.g. a color.
	 */
	private String keyText;

	/**
	 * Create a new canvas layer.
	 */
	public CanvasLayer() {
		canvas = Document.get().createCanvasElement();
		context = canvas.getContext2d().cast();
	}

	/**
	 * Check whether the layer holds content drawn for the key {@code numbers} and
	 * {@code text}. If not, the key is stored and the caller must redraw the
	 * content, see {@link #prepare(Context2d)}.
	 *
	 * @param numbers the numerical part of the key, e.g. sizes, offsets, scales
	 *                and versions
	 * @param text    the textual part of the key, e.g. a color
	 * @return {@code true} if the content of the layer is valid
	 */
	public boolean isValid(double[] numbers, String text) {
		if (key != null && Arrays.equals(key, numbers)
				&& (keyText == null ? text == null : keyText.equals(text)))
			return true;
		key = Arrays.copyOf(numbers, numbers.length);
		keyText = text;
		return false;
	}

	/**
	 * Invalidate the content of the layer, such that the next check with
	 * {@link #isValid(double[], String)} fails.
	 */
	public void invalidate() {
		key = null;
	}

	/**
	 * Prepare the layer for redrawing its content: match the size of the canvas
	 * of {@code g}, clear the layer and adopt the current transformation of
	 * {@code g}, such that drawing onto the layer equals drawing onto {@code g}.
	 *
	 * @param g the graphics context of the canvas to match
	 * @return the graphics context of the layer
	 */
	public MyContext2d prepare(Context2d g) {
		CanvasElement target = g.getCanvas();
		int width = target.getWidth();
		int height = target.getHeight();
		if (canvas.getWidth() != width || canvas.getHeight() != height) {
			canvas.setWidth(width);
			canvas.setHeight(height);
		}
		context.setTransform(1, 0, 0, 1, 0, 0);
		context.clearRect(0, 0, width, height);
		copyTransform(g, context);
		return context;
	}

	/**
	 * Draw the layer onto the graphics context {@code g}, which must belong to a
	 * canvas of the same size. The state of {@code g} is left unchanged.
	 *
	 * @param g the graphics context to draw on
	 */
	public void draw(Context2d g) {
		g.save();
		g.setTransform(1, 0, 0, 1, 0, 0);
		g.drawImage(canvas, 0, 0);
		g.restore();
	}

	/**
	 * Copy the current transformation of the graphics context {@code from} to
	 * the graphics context {@code to}.
	 *
	 * @param from the graphics context to copy the transformation from
	 * @param to   the graphics context to copy the transformation to
	 */
	private static native void copyTransform(Context2d from, Context2d to)
	/*-{
		to.setTransform(from.getTransform());
	}-*/;
}
