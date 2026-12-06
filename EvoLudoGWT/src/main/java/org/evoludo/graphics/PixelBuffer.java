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

import org.evoludo.util.CLOParser;
import org.evoludo.util.Color;

import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.canvas.dom.client.ImageData;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.dom.client.CanvasElement;
import com.google.gwt.dom.client.Document;

/**
 * Offscreen bitmap with one pixel per cell of a lattice. Drawing a lattice as
 * one scaled bitmap, see
 * {@link #draw(Context2d, int, int, int, int, double, double, double, double)},
 * replaces one {@code fillStyle} change and one {@code fillRect} per cell,
 * which dominate the drawing of large lattices, by a single {@code drawImage}
 * call.
 * <p>
 * The colors of the cells are CSS color strings, as produced by
 * {@link org.evoludo.simulator.ColorMapCSS}. They are converted into RGBA once
 * and cached, such that each frame only looks up the colors of the cells and
 * copies them into the bitmap.
 * <p>
 * <strong>Implementation note:</strong> the loop over all cells, including the
 * cache lookup, runs in JavaScript, see
 * {@link #fill(ImageData, String[], int, int, JavaScriptObject, int)}: in Java
 * the lookup through {@code HashMap} and the boxing of colors cost several
 * times more per cell. Only colors missing from the cache are converted in
 * Java, see {@link #toRGBA(String)}.
 *
 * @author Christoph Hauert
 */
public class PixelBuffer {

	/**
	 * The maximum number of CSS colors in the cache. Continuous color maps can
	 * produce many distinct colors over time; the cache is cleared when it
	 * exceeds this size.
	 */
	private static final int MAX_CACHED_COLORS = 1 << 16;

	/**
	 * The offscreen canvas holding the bitmap.
	 */
	private final CanvasElement canvas;

	/**
	 * The pixels of the bitmap, or {@code null} if not yet allocated.
	 */
	private ImageData image;

	/**
	 * The width of the bitmap in pixels, i.e. cells.
	 */
	private int width;

	/**
	 * The height of the bitmap in pixels, i.e. cells.
	 */
	private int height;

	/**
	 * The cache that maps CSS color strings onto RGBA colors, packed into an
	 * {@code int} as {@code 0xRRGGBBAA}. This is a JavaScript {@code Map}.
	 */
	private final JavaScriptObject cache = createCache();

	/**
	 * Create a new pixel buffer.
	 */
	public PixelBuffer() {
		canvas = Document.get().createCanvasElement();
	}

	/**
	 * Copy the colors of a lattice of {@code w} by {@code h} cells into the
	 * bitmap and resize it if needed. The cells are stored row by row in
	 * {@code colors}, starting with the bottom row: the bottom row of the lattice
	 * becomes the last row of the bitmap. Missing (or invalid) colors are
	 * transparent.
	 *
	 * @param colors the CSS colors of the cells
	 * @param w      the number of cells per row
	 * @param h      the number of rows
	 */
	public void update(String[] colors, int w, int h) {
		if (image == null || w != width || h != height) {
			width = w;
			height = h;
			canvas.setWidth(w);
			canvas.setHeight(h);
			image = canvas.getContext2d().createImageData(w, h);
		}
		fill(image, colors, w, h, cache, MAX_CACHED_COLORS);
		canvas.getContext2d().putImageData(image, 0, 0);
	}

	/**
	 * Draw the region {@code (sx,sy)} of width {@code sw} and height {@code sh}
	 * of the bitmap onto the graphics context {@code g} into the rectangle with
	 * origin at {@code (x,y)}, width {@code w} and height {@code h}. The bitmap
	 * is scaled up without smoothing, such that each of its pixels becomes a sharp
	 * rectangle. The state of {@code g} is left unchanged.
	 *
	 * @param g  the graphics context to draw on
	 * @param sx the {@code x}-coordinate of the region in the bitmap
	 * @param sy the {@code y}-coordinate of the region in the bitmap
	 * @param sw the width of the region in the bitmap
	 * @param sh the height of the region in the bitmap
	 * @param x  the {@code x}-coordinate of the origin
	 * @param y  the {@code y}-coordinate of the origin
	 * @param w  the width of the rectangle
	 * @param h  the height of the rectangle
	 */
	public void draw(Context2d g, int sx, int sy, int sw, int sh, double x, double y, double w, double h) {
		g.save();
		setImageSmoothing(g, false);
		g.drawImage(canvas, sx, sy, sw, sh, x, y, w, h);
		g.restore();
	}

	/**
	 * Convert the CSS color {@code css} into RGBA, packed into an {@code int} as
	 * {@code 0xRRGGBBAA}. Called from
	 * {@link #fill(ImageData, String[], int, int, JavaScriptObject, int)} for
	 * colors missing from the cache.
	 *
	 * @param css the CSS color
	 * @return the packed RGBA color, or {@code 0} (transparent) if {@code css} is
	 *         missing or invalid
	 */
	private static int toRGBA(String css) {
		Color color = CLOParser.parseColor(css);
		if (color == null)
			return 0;
		return (color.getRed() << 24) | (color.getGreen() << 16) | (color.getBlue() << 8) | color.getAlpha();
	}

	/**
	 * Create the cache of RGBA colors.
	 *
	 * @return the empty cache, a JavaScript {@code Map}
	 */
	private static native JavaScriptObject createCache()
	/*-{
		return new Map();
	}-*/;

	/**
	 * Copy the colors {@code colors} of a lattice of {@code w} by {@code h} cells
	 * into the pixels of {@code image}, flipping rows such that the first row of
	 * {@code colors} becomes the last row of {@code image}. Colors are looked up in
	 * {@code cache}; missing colors are converted by {@link #toRGBA(String)} and
	 * added. The cache is cleared when it reaches {@code maxCached} colors.
	 *
	 * @param image     the image data to fill
	 * @param colors    the CSS colors of the cells
	 * @param w         the number of cells per row
	 * @param h         the number of rows
	 * @param cache     the cache of RGBA colors
	 * @param maxCached the maximum number of colors in the cache
	 */
	private static native void fill(ImageData image, String[] colors, int w, int h, JavaScriptObject cache,
			int maxCached)
	/*-{
		var px = image.data;
		for (var row = 0; row < h; row++) {
			var src = row * w;
			var dst = (h - 1 - row) * w * 4;
			for (var col = 0; col < w; col++) {
				var css = colors[src + col];
				var rgba = cache.get(css);
				if (rgba === undefined) {
					rgba = @org.evoludo.graphics.PixelBuffer::toRGBA(Ljava/lang/String;)(css);
					if (cache.size >= maxCached)
						cache.clear();
					cache.set(css, rgba);
				}
				px[dst] = rgba >>> 24;
				px[dst + 1] = (rgba >>> 16) & 0xff;
				px[dst + 2] = (rgba >>> 8) & 0xff;
				px[dst + 3] = rgba & 0xff;
				dst += 4;
			}
		}
	}-*/;

	/**
	 * Enable or disable smoothing when drawing scaled images onto {@code g}.
	 *
	 * @param g       the graphics context
	 * @param enabled {@code true} to smooth scaled images
	 */
	private static native void setImageSmoothing(Context2d g, boolean enabled)
	/*-{
		g.imageSmoothingEnabled = enabled;
	}-*/;
}
