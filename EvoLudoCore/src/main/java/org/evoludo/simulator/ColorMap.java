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

package org.evoludo.simulator;

import java.util.Arrays;

import org.evoludo.math.ArrayMath;
import org.evoludo.simulator.models.IBSMCPopulation;
import org.evoludo.simulator.models.PDE;
import org.evoludo.util.Color;

/**
 * Interface for mapping data to colors.
 * <p>
 * Colors are handled very differently in JRE and GWT as well as for HTML
 * <code>canvas</code>'es and WebGL. This class provides a unified interface,
 * which hides the implementation details.
 * <p>
 * <strong>Note:</strong>
 * <ol>
 * <li>the interface provides a number of useful methods to blend colors.
 * <li>the implementation of all methods is optional because not all may be
 * adequate for every data-to-color mapping.
 * <li>the <code>translate(...)</code> methods fill in arrays of type
 * <code>Object[]</code> or return <code>Object</code>'s, respectively. This
 * ambiguity is required to render the interface agnostic to the different
 * implementations.
 * <li>colors are set and manipulated as {@link Color}s, which the
 * {@link Platform} of the color map converts into the color objects of type
 * {@code T} required by the graphics, e.g. CSS strings (for
 * <code>canvas</code>), materials (for WebGL) or {@code java.awt.Color} (for
 * JRE).
 * </ol>
 * 
 * @author Christoph Hauert
 *
 * @param <T> type of color object: String or
 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
 *            MeshLambertMaterial} for GWT and
 *            {@code java.awt.Color} for JRE
 * 
 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
 * @see Color
 */
public abstract class ColorMap<T extends Object> {

	/**
	 * The platform specific representation of colors. A platform converts packed
	 * {@code 0xAARRGGBB} colors into color objects of type {@code T} and allocates
	 * arrays of them. This is all a color map needs to know about the platform:
	 * the color maps themselves are platform agnostic.
	 *
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and {@code java.awt.Color} for JRE
	 *
	 * @see org.evoludo.simulator.ColorMapCSS#PLATFORM
	 * @see org.evoludo.simulator.ColorMap3D#PLATFORM
	 */
	public interface Platform<T> {

		/**
		 * Convert the packed color {@code argb} into a color object of type
		 * {@code T}.
		 *
		 * @param argb the color packed as {@code 0xAARRGGBB}
		 * @return the color object
		 */
		T convert(int argb);

		/**
		 * Allocate an array for {@code size} color objects of type {@code T}.
		 *
		 * @param size the number of colors
		 * @return the new array
		 */
		T[] newArray(int size);

		/**
		 * Allocate a two dimensional array for {@code rows}&times;{@code cols} color
		 * objects of type {@code T}.
		 *
		 * @param rows the number of rows
		 * @param cols the number of columns
		 * @return the new array
		 */
		T[][] newArray(int rows, int cols);
	}

	/**
	 * The platform that converts colors into color objects of type {@code T}.
	 */
	protected final Platform<T> platform;

	/**
	 * Protected constructor to restrict instantiation to subclasses.
	 *
	 * @param platform the platform that converts colors into color objects of type
	 *                 {@code T}
	 */
	protected ColorMap(Platform<T> platform) {
		this.platform = platform;
	}

	/**
	 * Useful constant for converting <code>int</code> representations of color
	 * channels (<code>0-255</code>) to floating point representations
	 * (<code>0-1</code>).
	 */
	protected static final double INV255 = 0.003921568627451;

	/**
	 * Placeholder color to flag data points that cannot be mapped onto a valid
	 * gradient color, e.g. because the value is <code>NaN</code> or lies outside
	 * the calibrated range. Deliberately garish so that such entries are
	 * impossible to miss when rendered, rather than silently reusing an
	 * arbitrary previous color or throwing an exception.
	 */
	public static final Color FAILED_COLOR = Color.MAGENTA;

	/**
	 * Translate the <code>data</code> array of <code>int</code> values to colors
	 * and store the results in the <code>color</code> array. The type of the
	 * <code>color</code> array depends on the implementation.
	 * <p>
	 * <strong>Note:</strong> for performance reasons no validity checks are
	 * performed on the data. If any data entry is negative or
	 * <code>&gt;nColors</code> an {@linkplain ArrayIndexOutOfBoundsException} is
	 * thrown.
	 * 
	 * @param data  the <code>int[]</code> array to convert to colors
	 * @param color the array for the resulting colors
	 * @return <code>true</code> if translation successful
	 */
	public boolean translate(int[] data, T[] color) {
		throw new UnsupportedOperationException("ColorMap.translate(int[], T[]) not implemented!");
	}

	/**
	 * Translate the multi-trait <code>double[]</code> array <code>data</code> to a
	 * color. The type of object returned depends on the implementation.
	 * 
	 * @param data the <code>double[]</code> array to convert to a color
	 * @return the color object
	 */
	public T translate(double[] data) {
		throw new UnsupportedOperationException("ColorMap.translate(double[]) not implemented!");
	}

	/**
	 * Translate the <code>data</code> array of <code>double</code> values to colors
	 * and store the results in the <code>color</code> array. The type of the
	 * <code>color</code> array depends on the implementation.
	 * <p>
	 * <strong>Note:</strong> whether <code>data</code> refers to a single or
	 * multiple traits is up to the implementation to decide. For example,
	 * {@link org.evoludo.simulator.models.IBSMCPopulation CXPopulation} stores
	 * multiple
	 * traits in a linear array.
	 * 
	 * @param data  the <code>double[]</code> array to convert to colors
	 * @param color the array for the resulting colors
	 * @return <code>true</code> if translation successful
	 */
	public boolean translate(double[] data, T[] color) {
		throw new UnsupportedOperationException("ColorMap.translate(double[], T[]) not implemented!");
	}

	/**
	 * Translate the <code>data</code> array of <code>double[]</code> multi-trait
	 * values to colors and store the results in the <code>color</code> array. The
	 * type of the <code>color</code> array depends on the implementation.
	 * 
	 * @param data  the <code>double[][]</code> array to convert to colors
	 * @param color the array for the resulting colors
	 * @return <code>true</code> if translation successful
	 */
	public boolean translate(double[][] data, T[] color) {
		throw new UnsupportedOperationException("ColorMap.translate(double[][], T[]) not implemented!");
	}

	/**
	 * Translate the <code>data1</code> and <code>data2</code> arrays of
	 * <code>double[]</code> multi-trait values to colors and store the results in
	 * the <code>color</code> array. The type of the <code>color</code> array
	 * depends on the implementation.
	 * <p>
	 * For example, frequencies and fitnesses, say <code>data1</code> and
	 * <code>data2</code>, respectively, yield the average fitness as
	 * <code>data1&middot;data2</code> (dot product), which then gets converted to a
	 * color.
	 * 
	 * @param data1 the first <code>double[]</code> array to convert to colors
	 * @param data2 the second <code>double[]</code> array to convert to colors
	 * @param color the array for the resulting colors
	 * @return <code>true</code> if translation successful
	 */
	public boolean translate(double[][] data1, double[][] data2, T[] color) {
		throw new UnsupportedOperationException("ColorMap.translate(double[][], double[][], T[]) not implemented!");
	}

	/**
	 * Utility method to convert the {@code color} into a color object of type
	 * {@code T}.
	 * 
	 * @param color the color to convert
	 * @return the color represented as an object of type {@code T}
	 */
	public T color2Color(Color color) {
		return platform.convert(color.getRGB());
	}

	/**
	 * Associates integer indices with colors.
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and
	 *            {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
	 * @see Color
	 */
	public static class Index<T> extends ColorMap<T> {

		/**
		 * Array of generic colors <code>T</code>.
		 */
		protected T[] colors;

		/**
		 * The source colors, needed by {@link #toGradient1D(int)}.
		 */
		protected Color[] srccolors;

		/**
		 * Number of colors
		 */
		protected final int nColors;

		/**
		 * Flag to indicate whether individuals that changed trait since the
		 * previous report are marked with a distinct color (the upper half of
		 * {@link #colors}, see {@link #translate(int[], Object[])}).
		 */
		protected boolean markChanged = true;

		/**
		 * Constructs a new, opaque index color map.
		 *
		 * @param platform  the platform that converts colors into type {@code T}
		 * @param srccolors the indexed colors
		 */
		public Index(Platform<T> platform, Color[] srccolors) {
			this(platform, srccolors, Color.OPAQUE);
		}

		/**
		 * Constructs a new index color map with transparency <code>alpha</code>.
		 * 
		 * @param platform  the platform that converts colors into type {@code T}
		 * @param srccolors the indexed colors
		 * @param alpha     the transparency of the colors
		 */
		public Index(Platform<T> platform, Color[] srccolors, int alpha) {
			super(platform);
			this.srccolors = srccolors;
			nColors = srccolors.length;
			colors = platform.newArray(nColors);
			for (int n = 0; n < nColors; n++)
				setColor(n, srccolors[n], alpha);
		}

		/**
		 * Get the array of colors tha backs this color map.
		 *
		 * @return the array of colors
		 */
		public T[] getColors() {
			return colors;
		}

		/**
		 * Set whether individuals that changed trait since the previous report are
		 * marked with a distinct color.
		 *
		 * @param markChanged {@code true} to mark recently changed traits
		 */
		public void setMarkChanged(boolean markChanged) {
			this.markChanged = markChanged;
		}

		/**
		 * Check whether individuals that changed trait since the previous report are
		 * marked with a distinct color.
		 *
		 * @return {@code true} if recently changed traits are marked
		 */
		public boolean getMarkChanged() {
			return markChanged;
		}

		/**
		 * Assign a new <code>color</code> to <code>index</code>.
		 * 
		 * @param index the index of the <code>color</code>
		 * @param color the new color for <code>index</code>
		 */
		public void setColor(int index, Color color) {
			setColor(index, color, Color.OPAQUE);
		}

		/**
		 * Assign a new <code>color</code> to <code>index</code> with transparency
		 * <code>alpha</code>.
		 * <p>
		 * <strong>Note:</strong> the transparency of the supplied color is always
		 * honoured.
		 * 
		 * @param index the index of the <code>color</code>
		 * @param color the new color for <code>index</code>
		 * @param alpha the transparency of the new color
		 */
		public void setColor(int index, Color color, int alpha) {
			if (index < 0 || index >= nColors)
				return;
			if (color.getAlpha() < Color.OPAQUE)
				this.colors[index] = color2Color(color);
			else
				this.colors[index] = color2Color(color.withAlpha(alpha));
		}

		@Override
		public boolean translate(int[] data, T[] color) {
			int len = data.length;
			// if not marking changes, ignore the "recently changed" flag encoded in
			// the upper half of data
			if (markChanged) {
				for (int n = 0; n < len; n++)
					color[n] = colors[data[n]];
			} else {
				int nt = nColors / 2;
				for (int n = 0; n < len; n++)
					color[n] = colors[data[n] % nt];
			}
			return true;
		}

		/**
		 * Convert the index colors into a 1D gradient with a total of {@code nIncr}
		 * shades.
		 * 
		 * @param nIncr the total number of color increments
		 * @return the 1D color gradient
		 */
		public Gradient1D<T> toGradient1D(int nIncr) {
			return new Gradient1D<>(platform, srccolors, nIncr);
		}
	}

	/**
	 * Abstract super class for color maps following a gradient.
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
	 * @see Color
	 */
	public abstract static class Gradient<T> extends ColorMap<T> {

		/**
		 * Protected constructor to restrict instantiation to subclasses.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 */
		protected Gradient(Platform<T> platform) {
			super(platform);
		}

		/**
		 * Cached, lazily converted {@link #FAILED_COLOR}, see
		 * {@link #getFailedColor()}.
		 */
		private T failedColor;

		/**
		 * Get the color of type {@code T} that flags a data point that failed to map
		 * onto a valid gradient color, see {@link #FAILED_COLOR}. The result is cached
		 * because this can be requested very frequently, e.g. once for every rendered
		 * cell in every single frame.
		 *
		 * @return the placeholder color signalling a failed data-to-color translation
		 */
		protected T getFailedColor() {
			if (failedColor == null)
				failedColor = color2Color(FAILED_COLOR);
			return failedColor;
		}

		/**
		 * Utility method for creating a smooth gradient ranging from color
		 * <code>start</code> to color <code>end</code> in <code>last-first</code>
		 * steps. The color gradient is stored in the array <code>gradient</code> from
		 * elements <code>first</code> to <code>last</code> (inclusive). The colors are
		 * mixed as in {@link #mixARGB(int, double, Color[], double[], int)}, such that
		 * a gradient from a transparent color fades in rather than darkens.
		 * 
		 * @param gradient the array for storing the color gradient
		 * @param start    the starting color
		 * @param first    the index in <code>gradient</code> for the <code>start</code>
		 *                 color
		 * @param end      the end color
		 * @param last     the index in <code>gradient</code> for the <code>end</code>
		 *                 color
		 */
		public void interpolateColors(T[] gradient, Color start, int first, Color end, int last) {
			int bg = start.getRGB();
			Color[] to = { end };
			double[] w = new double[1];
			for (int n = first; n < last; n++) {
				w[0] = (double) (n - first) / (double) (last - first);
				gradient[n] = platform.convert(mixARGB(bg, 1.0 - w[0], to, w, 1));
			}
			gradient[last] = color2Color(end);
		}

		/**
		 * Utility method for creating a smooth gradient spanning all colors in the
		 * array <code>colors</code>. An equal number of shades are created between two
		 * adjacent colors. The color gradient is stored in the array
		 * <code>gradient</code>.
		 * 
		 * @param gradient the array for storing the color gradient
		 * @param colors   the array of colors for the gradient
		 */
		public void interpolateColors(T[] gradient, Color[] colors) {
			int parts = colors.length - 1;
			int nGradient = gradient.length - 1;
			for (int n = 0; n < parts; n++)
				interpolateColors(gradient, colors[n], n * nGradient / parts, colors[n + 1],
						(n + 1) * nGradient / parts);
		}

		/**
		 * Mix the background color {@code bg} with weight {@code wbg} and the first
		 * {@code n} colors in {@code colors} with weights {@code weights}. This is the
		 * common rule of {@link Gradient2D} and {@link GradientND}:
		 * <ul>
		 * <li>Alpha is the weighted average of the alpha components, such that the
		 * transparency of the colors is preserved: opaque colors yield an opaque mix.
		 * <li>The color components add up, each weighted by its share of the alpha
		 * (premultiplied alpha), capped at {@code 255}. With weights that sum to one
		 * (a dependent trait, whose color serves as the background, makes up the
		 * remainder) this is the weighted average of the colors, while with
		 * {@code wbg = 1} the colors are added onto the background, typically black.
		 * A transparent background thus makes the colors fade out rather than darken.
		 * </ul>
		 *
		 * @param bg      the background color packed as {@code 0xAARRGGBB}
		 * @param wbg     the weight of the background color
		 * @param colors  the colors to mix
		 * @param weights the weights of the colors
		 * @param n       the number of colors to mix
		 * @return the mixed color packed as {@code 0xAARRGGBB}
		 */
		protected static int mixARGB(int bg, double wbg, Color[] colors, double[] weights, int n) {
			double sum = wbg;
			double wa = wbg * (bg >>> 24);
			double alpha = wa;
			double red = wa * ((bg >> 16) & 0xff);
			double green = wa * ((bg >> 8) & 0xff);
			double blue = wa * (bg & 0xff);
			for (int i = 0; i < n; i++) {
				double w = weights[i];
				int c = colors[i].getRGB();
				sum += w;
				wa = w * (c >>> 24);
				alpha += wa;
				red += wa * ((c >> 16) & 0xff);
				green += wa * ((c >> 8) & 0xff);
				blue += wa * (c & 0xff);
			}
			if (alpha <= 0.0 || sum <= 0.0)
				return 0;
			// un-premultiply: divide by the average alpha, alpha / sum
			double scale = sum / alpha;
			return component(alpha / sum) << 24 | component(red * scale) << 16 | component(green * scale) << 8
					| component(blue * scale);
		}

		/**
		 * Round the color component {@code value} to the nearest integer and cap it
		 * to {@code 0}&ndash;{@code 255}.
		 *
		 * @param value the color component
		 * @return the rounded and capped component
		 */
		private static int component(double value) {
			if (value >= 254.5)
				return 255;
			if (value <= 0.0)
				return 0;
			return (int) (value + 0.5);
		}

		/**
		 * Translate the <code>double</code> value <code>data</code> to a color
		 * gradient. The type of object returned depends on the implementation.
		 * 
		 * @param data the <code>double</code> value to convert to a color
		 * @return the color object
		 */
		public T translate(double data) {
			throw new UnsupportedOperationException("ColorMap.translate(double) not implemented!");
		}
	}

	/**
	 * Color gradient following the hue.
	 * <p>
	 * The actual data-to-color translation is performed in the super class.
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and
	 *            {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D
	 * @see Color
	 */
	public static class Hue<T> extends Gradient1D<T> {

		/**
		 * Construct a new Hue color map, starting at a hue of <code>0.0</code> (red) up
		 * to hue <code>1.0</code> (red, again) with a total of {@code nIncr} colors.
		 * The default range for mapping data values onto the color gradient is
		 * <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param nIncr    the number of colors; negative values reverse the
		 *                 direction of the hue
		 * 
		 * @see #setRange(double, double)
		 */
		public Hue(Platform<T> platform, int nIncr) {
			this(platform, 0.0, 1.0, nIncr);
		}

		/**
		 * Construct a new Hue color map, starting at a hue of {@code start} up to hue
		 * {@code end} with a total of {@code |nIncr|} colors. For negative
		 * {@code nIncr} the hue decreases. The default range for mapping data values
		 * onto the color gradient is <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param start    the starting hue
		 * @param end      the ending hue
		 * @param nIncr    the number of colors; negative values reverse the
		 *                 direction of the hue
		 * 
		 * @see #setRange(double, double)
		 * @see #setHueRange(double, double, boolean)
		 */
		public Hue(Platform<T> platform, double start, double end, int nIncr) {
			super(platform, Math.abs(nIncr), -1);
			setHueRange(start, end, nIncr > 0);
		}

		/**
		 * Set hues ranging from {@code start} to {@code end} in increasing colors.
		 * 
		 * <strong>Notes:</strong>
		 * <ol>
		 * <li>If <code>end&le;start</code> the colors warp around through red.
		 * <li>The saturation and brightness of the gradient are both maximal.
		 * </ol>
		 * 
		 * @param start the starting hue
		 * @param end   the ending hue
		 */
		public void setHueRange(double start, double end) {
			setHueRange(start, end, true);
		}

		/**
		 * Set the hues ranging from {@code start} to {@code end} in increasing or
		 * decreasing colors.
		 * 
		 * <strong>Notes:</strong>
		 * <ol>
		 * <li>If <code>end&le;start</code> the colors warp around through red.
		 * <li>If <code>ascending == false</code> the hue is interpolated in
		 * reverse.
		 * <li>The saturation and brightness of the gradient are both maximal.
		 * </ol>
		 * 
		 * @param start     the starting hue
		 * @param end       the ending hue
		 * @param ascending {@code true} to increment the hue value
		 */
		public void setHueRange(double start, double end, boolean ascending) {
			double huevalue = start;
			double hueincr = (ascending ? 1.0 : -1.0) * ((end > start) ? (end - start) : (end + 1.0 - start))
					/ nGradient;
			for (int c = 0; c <= nGradient; c++) {
				gradient[c] = platform.convert(0xff000000 | Color.hsb2rgb(huevalue, 1.0, 1.0));
				huevalue += hueincr;
			}
		}
	}

	/**
	 * One dimensional color gradient spanning two or more colors
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
	 * @see Color
	 */
	public static class Gradient1D<T> extends Gradient<T> {

		/**
		 * Reference to pre-allocated gradient colors.
		 */
		protected T[] gradient;

		/**
		 * Number of colors in the gradient: <code>nGradient+1</code>.
		 */
		protected final int nGradient;

		/**
		 * Minimum data value. This value is mapped onto color <code>gradient[0]</code>.
		 */
		protected double min;

		/**
		 * Helper variable to make the mapping from a range of data values to indices of
		 * the gradient array more efficient: <code>map=nBins/(max-min)</code>, where
		 * <code>max</code> maximum data value to be mapped.
		 */
		protected double map;

		/**
		 * The index of the trait that this gradient refers to (or {@code -1} if not
		 * applicable).
		 */
		protected final int trait;

		/**
		 * Construct color gradient ranging from color {@code start} to color
		 * {@code end} with a total of {@code nIncr} colors. The default range for
		 * mapping data values onto the color gradient is <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param start    the starting color
		 * @param end      the ending color
		 * @param nIncr    the number of colors in the gradient
		 * 
		 * @see #setRange(double, double)
		 */
		public Gradient1D(Platform<T> platform, Color start, Color end, int nIncr) {
			this(platform, new Color[] { start, end }, 0, nIncr);
		}

		/**
		 * Construct color gradient ranging from color {@code start} to color
		 * {@code end} for the trait with index {@code trait} with a total of
		 * {@code nIncr} colors. The default range for mapping data values onto the
		 * color gradient is <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param start    the starting color
		 * @param end      the ending color
		 * @param trait    the trait index for the color gradient
		 * @param nIncr    the number of colors in the gradient
		 * 
		 * @see #setRange(double, double)
		 */
		public Gradient1D(Platform<T> platform, Color start, Color end, int trait, int nIncr) {
			this(platform, new Color[] { start, end }, trait, nIncr);
		}

		/**
		 * Construct color gradient running through all the colors in the array
		 * <code>colors</code> with a total of {@code nIncr} colors. The default range
		 * for mapping data values onto the color gradient is <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the equally spaced reference colors of the gradient
		 * @param nIncr    the number of colors in the gradient
		 * 
		 * @see #setRange(double, double)
		 */
		public Gradient1D(Platform<T> platform, Color[] colors, int nIncr) {
			this(platform, colors, 0, nIncr);
		}

		/**
		 * Construct color gradient running through all the colors in the array
		 * <code>colors</code> for the trait with index {@code trait} (or {@code -1} if
		 * not applicable) with a total of {@code nIncr} colors. The number of
		 * interpolated intermediate colors between two subsequent entries in
		 * <code>colors</code> is <code>(nIncr-1)/(N-1)</code>, where <code>N</code> is
		 * the number of colors in <code>colors</code>. The default range for mapping
		 * data values onto the color gradient is <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the equally spaced reference colors of the gradient
		 * @param trait    the trait index for the color gradient
		 * @param nIncr    the number of colors in the gradient
		 * 
		 * @see #setRange(double, double)
		 */
		public Gradient1D(Platform<T> platform, Color[] colors, int trait, int nIncr) {
			this(platform, nIncr, trait);
			setGradient(colors, trait);
		}

		/**
		 * For internal use only. Allocates the gradient with a total of {@code nIncr}
		 * colors for the trait with index {@code trait} but leaves it empty. The
		 * default range for mapping data values onto the color gradient is
		 * <code>[0.0, 1.0]</code>.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param nIncr    the number of colors in the gradient
		 * @param trait    the trait index for the color gradient
		 * 
		 * @see #setRange(double, double)
		 */
		protected Gradient1D(Platform<T> platform, int nIncr, int trait) {
			super(platform);
			gradient = platform.newArray(nIncr);
			this.trait = trait;
			nGradient = nIncr - 1;
			setRange(0.0, 1.0);
		}

		/**
		 * Assign a new <code>color</code> to the gradient for <code>value</code>.
		 * 
		 * @param value the value of the <code>color</code>
		 * @param color the new color for <code>value</code>
		 */
		public void setColor(double value, Color color) {
			setColor(value, color, Color.OPAQUE);
		}

		/**
		 * Assign a new <code>color</code> to the gradient for <code>value</code> with
		 * transparency <code>alpha</code>.
		 * <p>
		 * <strong>Note:</strong> the transparency of the supplied color is always
		 * honoured but overruled if {@code alpha != 255}.
		 * 
		 * @param value the value of the <code>color</code>
		 * @param color the new color for <code>value</code>
		 * @param alpha the transparency of the new color
		 */
		public void setColor(double value, Color color, int alpha) {
			int bin = binOf(value);
			if (bin < 0)
				return;
			if (alpha == Color.OPAQUE && color.getAlpha() < Color.OPAQUE)
				gradient[bin] = color2Color(color);
			else
				gradient[bin] = color2Color(color.withAlpha(alpha));
		}

		/**
		 * Utility method to calculate the index of the gradient color that corresponds
		 * to {@code value}. Returns {@code -1} if {@code value} is invalid or lies
		 * outside the range of the gradient.
		 * 
		 * @param value the value to convert to a bin index of the gradient
		 * @return the index of the bin or {@code -1}
		 */
		protected int binOf(double value) {
			if (!Double.isFinite(value)) // protect against NaN
				return -1;
			int bin = (int) Math.rint((value - min) * map);
			if (bin > nGradient)
				return -1;
			return bin;
		}

		/**
		 * Utility method to calculate the index of {@code color} in the gradient.
		 *
		 * @param color the color to locate
		 * @return the index of the bin or {@code -1} if not found
		 */
		public int binOf(T color) {
			if (color == null)
				return -1;
			for (int bin = 0; bin <= nGradient; bin++) {
				T ref = gradient[bin];
				if (ref == color || color.equals(ref))
					return bin;
			}
			return -1;
		}

		/**
		 * Map a gradient {@code color} back to a normalized value in {@code [0,1]}.
		 *
		 * @param color the color to map
		 * @return normalized value corresponding to the color, or {@link Double#NaN}
		 *         if not found
		 */
		public double normalize(T color) {
			int bin = binOf(color);
			if (bin < 0)
				return Double.NaN;
			return (nGradient <= 0 ? 0.0 : (double) bin / nGradient);
		}

		/**
		 * Map a normalized value in {@code [0,1]} back to the represented data value.
		 *
		 * @param normalized the normalized value
		 * @return the corresponding data value, or {@link Double#NaN} if invalid
		 */
		public double denormalize(double normalized) {
			if (!Double.isFinite(normalized))
				return Double.NaN;
			if (map == 0.0 || nGradient <= 0)
				return min;
			return min + normalized * nGradient / map;
		}

		/**
		 * Map gradient {@code color} back to the represented data value.
		 *
		 * @param color the color to map
		 * @return data value corresponding to the color, or {@link Double#NaN} if not
		 *         found
		 */
		public double valueOf(T color) {
			return denormalize(normalize(color));
		}

		/**
		 * Sets the gradient to span the colors in the array {@code colors}.
		 * 
		 * @param colors the array of colors for the gradient
		 */
		public void setGradient(Color[] colors) {
			setGradient(colors, 0);
		}

		/**
		 * Sets the gradient for the trait with index {@code trait} to span the colors
		 * in the array {@code colors}.
		 * 
		 * @param colors the array of colors for the gradient
		 * @param trait  the trait index for the color gradient
		 */
		public void setGradient(Color[] colors, int trait) {
			int parts = colors.length - 1;
			for (int n = 0; n < parts; n++)
				interpolateColors(gradient, colors[n], n * nGradient / parts, colors[n + 1],
						(n + 1) * nGradient / parts);
		}

		/**
		 * Sets the range of values spanned by the gradient to {@code [min,max]}.
		 * 
		 * @param min the minimum value of the gradient
		 * @param max the maximum value of the gradient
		 */
		public void setRange(double min, double max) {
			this.min = min;
			map = max <= min ? 0.0 : nGradient / (max - min);
		}

		/**
		 * Get the current minimum value covered by this gradient.
		 *
		 * @return the minimum value of the current gradient range
		 */
		public double getMin() {
			return min;
		}

		/**
		 * Get the current maximum value covered by this gradient.
		 *
		 * @return the maximum value of the current gradient range
		 */
		public double getMax() {
			return map <= 0.0 ? min : min + nGradient / map;
		}

		@Override
		public T translate(double data) {
			int bin = binOf(data);
			return bin < 0 ? getFailedColor() : gradient[bin];
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong> entries whose value is invalid or lies
		 * outside the range of the gradient are rendered in {@link #getFailedColor()}
		 * instead of throwing an exception or silently reusing whatever color
		 * happened to be in <code>color[n]</code> before; see {@link #binOf}.
		 */
		@Override
		public boolean translate(double[] data, T[] color) {
			int len = data.length;
			for (int n = 0; n < len; n++) {
				int bin = binOf(data[n]);
				color[n] = bin < 0 ? getFailedColor() : gradient[bin];
			}
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong>
		 * <ol>
		 * <li>Each entry in <code>data</code> is assumed to be one dimensional (only
		 * first entry used) and converted to the corresponding gradient color and
		 * returned in the <code>color</code> array.
		 * <li>Entries whose value is invalid or lies outside the range of the
		 * gradient are rendered in {@link #getFailedColor()} instead of throwing an
		 * exception or silently reusing whatever color happened to be in
		 * <code>color[n]</code> before; see {@link #binOf}.
		 * </ol>
		 *
		 * @see PDE
		 */
		@Override
		public boolean translate(double[][] data, T[] color) {
			int len = data.length;
			for (int n = 0; n < len; n++) {
				int bin = binOf(data[n][trait]);
				color[n] = bin < 0 ? getFailedColor() : gradient[bin];
			}
			return true;
		}

		/**
		 * {@inheritDoc}
		 * 
		 * @see PDE
		 */
		@Override
		public boolean translate(double[][] data1, double[][] data2, T[] color) {
			int len = color.length;
			for (int n = 0; n < len; n++)
				color[n] = translate(ArrayMath.dot(data1[n], data2[n]));
			return true;
		}
	}

	/**
	 * Two dimensional color gradient with one color for each dimension.
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and
	 *            {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
	 * @see Color
	 */
	public static class Gradient2D<T> extends Gradient<T> {

		/**
		 * Reference to pre-allocated gradient colors.
		 */
		protected T[][] gradient;

		/**
		 * Number of colors in the gradient: <code>nGradient+1</code>.
		 */
		protected final int nGradient;

		/**
		 * Number of traits in the gradient: <code>nTraits=2</code>. This is only for
		 * convenience and readability of the code.
		 */
		protected final int nTraits;

		/**
		 * Minimum data value. This value is mapped onto color <code>gradient[0]</code>.
		 */
		protected double[] min;

		/**
		 * Helper variable to make the mapping from a range of data values to indices of
		 * the gradient array more efficient: <code>map=nBins/(max-min)</code>, where
		 * <code>max</code> maximum data value to be mapped.
		 */
		protected double[] map;

		/**
		 * The index of the color for the first trait.
		 */
		int trait1 = 0;

		/**
		 * The index of the color for the second trait.
		 */
		int trait2 = 1;

		/**
		 * The flag to indicate whether the data lies on a simplex, i.e. a dependent
		 * trait makes up the remainder of the other traits and its color is mixed in
		 * accordingly. Otherwise each trait spans its full range and the trait colors
		 * are added onto a background color.
		 */
		protected boolean simplex = false;

		/**
		 * Construct a 2D color gradient without a dependent trait and with
		 * {@code nIncr} shades in each dimension, see
		 * {@link #Gradient2D(Platform, Color[], int, int)}.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the array of trait colors
		 * @param nIncr    the number of shades in each dimension
		 */
		public Gradient2D(Platform<T> platform, Color[] colors, int nIncr) {
			this(platform, colors, -1, nIncr);
		}

		/**
		 * Construct a 2D color gradient with {@code nIncr} shades in each dimension.
		 * With a dependent trait ({@code dep >= 0}) the gradient is created on a
		 * simplex: the colors of the two traits are averaged, weighted by their values
		 * {@code x1, x2}, with the color of the dependent trait making up the
		 * remainder {@code 1-x1-x2}. Without a dependent trait ({@code dep < 0}) the
		 * colors of the two traits, weighted by their values, are added on black, see
		 * {@link #Gradient2D(Platform, Color[], int, Color, int)}. In both cases see
		 * {@link #mixARGB(int, double, Color[], double[], int)}.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the array of trait colors
		 * @param dep      the index of the dependent trait
		 * @param nIncr    the number of shades in each dimension
		 */
		public Gradient2D(Platform<T> platform, Color[] colors, int dep, int nIncr) {
			this(platform, dep < 0 ? 2 : 3, nIncr - 1);
			init(colors, dep, dep < 0 ? Color.BLACK : null);
		}

		/**
		 * Construct a 2D color gradient with {@code nIncr} shades in each dimension
		 * for data with three traits, where the trait {@code skip} is not shown, e.g.
		 * vacant space in ecological models. The colors of the two other traits,
		 * weighted by their values {@code x1, x2}, are added onto the background
		 * {@code bg}, which fills the remainder {@code max(0, 1-x1-x2)}, see
		 * {@link #mixARGB(int, double, Color[], double[], int)}. Unlike on a simplex,
		 * each trait spans its full range, such that both can be at their maximum.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the array of trait colors
		 * @param skip     the index of the trait that is not shown
		 * @param bg       the background color
		 * @param nIncr    the number of shades in each dimension
		 */
		public Gradient2D(Platform<T> platform, Color[] colors, int skip, Color bg, int nIncr) {
			this(platform, skip < 0 ? 2 : 3, nIncr - 1);
			init(colors, skip, bg);
		}

		/**
		 * Helper to create the gradient colors. With a background color {@code bg}
		 * the trait colors are added onto {@code bg}, otherwise the gradient is
		 * created on the simplex with the dependent trait {@code dep}.
		 * 
		 * @param colors the array of trait colors
		 * @param dep    the index of the dependent trait or of the trait not shown
		 * @param bg     the background color or {@code null} for a simplex
		 */
		private void init(Color[] colors, int dep, Color bg) {
			int nIncr = nGradient + 1;
			switch (dep) {
				case 0:
					trait1 = 1;
					trait2 = 2;
					break;
				case 1:
					trait1 = 0;
					trait2 = 2;
					break;
				default:
					trait1 = 0;
					trait2 = 1;
					break;
			}
			gradient = platform.newArray(nIncr, nIncr);
			Color[] pair = { colors[trait1], colors[trait2] };
			double[] w = new double[2];
			double inc = 1.0 / nGradient;
			if (bg != null) {
				// add the trait colors on the background, which fills the remainder
				int argb = bg.getRGB();
				for (int i = 0; i <= nGradient; i++) {
					w[0] = i * inc;
					for (int j = 0; j <= nGradient; j++) {
						w[1] = j * inc;
						double wbg = Math.max(0.0, 1.0 - w[0] - w[1]);
						gradient[i][j] = platform.convert(mixARGB(argb, wbg, pair, w, 2));
					}
				}
				return;
			}
			simplex = true;
			// create color gradient on simplex
			// pre-fill the entire (square) array with the failed color first: only the
			// triangular region with bin0+bin1<=nGradient is populated below, e.g.
			// because rounding in binOf (or bin0,bin1 that end up on inconsistent
			// scales, see #setRange(double[], double[], int)) can land outside the
			// triangle; the array is allocated in full regardless, so this costs no
			// additional memory, just replaces its default null entries
			for (T[] row : gradient)
				Arrays.fill(row, getFailedColor());
			int colordep = colors[dep].getRGB();
			for (int i = 0; i <= nGradient; i++) {
				w[0] = i * inc;
				for (int j = 0; j <= nGradient - i; j++) {
					w[1] = j * inc;
					// remainder computed from the bins to stay exactly non-negative
					double wdep = (nGradient - i - j) * inc;
					gradient[i][j] = platform.convert(mixARGB(colordep, wdep, pair, w, 2));
				}
			}
		}

		/**
		 * For internal use only. Initialize color gradient for {@code nTraits} and
		 * {@code nGradient} increments. The default range for mapping data values onto
		 * the color gradient is <code>[0.0, 1.0]<sup>nTraits</sup></code>.
		 * 
		 * @param platform  the platform that converts colors into type {@code T}
		 * @param nTraits   the number of traits
		 * @param nGradient the number of color interpolations
		 * 
		 * @see #setRange(double, double)
		 */
		protected Gradient2D(Platform<T> platform, int nTraits, int nGradient) {
			super(platform);
			this.nTraits = nTraits;
			this.nGradient = nGradient;
			min = new double[nTraits];
			map = new double[nTraits];
			setRange(0.0, 1.0);
		}

		/**
		 * Assign a new <code>color</code> to the gradient for <code>value</code>.
		 * 
		 * @param value the value of the <code>color</code>
		 * @param color the new color for <code>value</code>
		 */
		public void setColor(double[] value, Color color) {
			setColor(value, color, Color.OPAQUE);
		}

		/**
		 * Assign a new <code>color</code> to the gradient for <code>value</code> with
		 * transparency <code>alpha</code>.
		 * <p>
		 * <strong>Note:</strong> the transparency of the supplied color is always
		 * honoured but overruled if {@code alpha != 255}.
		 * 
		 * @param value the value of the <code>color</code>
		 * @param color the new color for <code>value</code>
		 * @param alpha the transparency of the new color
		 */
		public void setColor(double[] value, Color color, int alpha) {
			int bin0 = binOf(value, trait1);
			if (bin0 < 0)
				return;
			int bin1 = binOf(value, trait2);
			if (bin1 < 0)
				return;
			if (alpha == Color.OPAQUE && color.getAlpha() < Color.OPAQUE)
				gradient[bin0][bin1] = color2Color(color);
			else
				gradient[bin0][bin1] = color2Color(color.withAlpha(alpha));
		}

		/**
		 * Utility method to calculate the index of the gradient color that corresponds
		 * to {@code value} for trait with index {@code trait}. Returns {@code -1} if
		 * {@code value} is invalid or lies outside the range of the gradient.
		 * 
		 * @param value the array of values to convert to a bin index of the gradient
		 * @param trait the index of the trait
		 * @return the index of the bin or {@code -1}
		 */
		protected int binOf(double[] value, int trait) {
			return binOf(value[trait], trait);
		}

		/**
		 * Utility method to calculate the index of the gradient color that corresponds
		 * to {@code value} for trait with index {@code trait}. Returns {@code -1} if
		 * {@code value} is invalid or lies outside the range of the gradient.
		 * 
		 * @param value the value to convert to a bin index of the gradient
		 * @param trait the index of the corresponding trait
		 * @return the index of the bin or {@code -1}
		 */
		protected int binOf(double value, int trait) {
			if (!Double.isFinite(value)) // protect against NaN
				return -1;
			int bin = (int) Math.rint((value - min[trait]) * map[trait]);
			if (bin > nGradient || bin < 0)
				return -1;
			return bin;
		}

		/**
		 * Sets the range of values spanned by the gradient to {@code [min,max]} in both
		 * dimensions.
		 * 
		 * @param min the minimum value of the gradient
		 * @param max the maximum value of the gradient
		 */
		public void setRange(double min, double max) {
			Arrays.fill(this.min, min);
			Arrays.fill(this.map, max <= min ? 0.0 : nGradient / (max - min));
		}

		/**
		 * Sets the range of values spanned by the gradient to {@code [min,max]} in both
		 * dimensions.
		 * 
		 * @param min the minimum value of the gradient
		 * @param max the maximum value of the gradient
		 */
		public void setRange(double[] min, double[] max) {
			setRange(min, max, -1);
		}

		/**
		 * Set the range of data values for <em>three</em> dimensional data with
		 * dependent trait. The index of the dependent trait is <code>idx</code> and is
		 * skipped. For every other trait <code>n</code> (<code>n&ne;idx</code>) the
		 * data range is <code>[min[n], max[n]]</code>, matching the indices used by
		 * {@link #trait1} and {@link #trait2} in {@link #binOf(double[], int)}.
		 *
		 * @param min the array with the minimum values
		 * @param max the array with the maximum values
		 * @param idx the index of the dependent trait
		 */
		public void setRange(double[] min, double[] max, int idx) {
			for (int n = 0; n < nTraits; n++) {
				if (n == idx)
					continue;
				double minn = min[n];
				double maxn = max[n];
				this.min[n] = minn;
				this.map[n] = maxn <= minn ? 0.0 : nGradient / (maxn - minn);
			}
		}

		/**
		 * Sets the range of values spanned by the gradient to {@code [min,max]} for the
		 * trait with index {@code index}.
		 * 
		 * @param min the minimum value of the gradient
		 * @param max the maximum value of the gradient
		 * @param idx the index of the trait
		 */
		public void setRange(double min, double max, int idx) {
			this.min[idx] = min;
			map[idx] = max <= min ? 0.0 : nGradient / (max - min);
		}

		/**
		 * Set the range of the independent traits on the simplex of a gradient with
		 * a dependent trait to {@code [0,max]}. All independent traits share the
		 * same scale, such that the data remains on the simplex: a sum of
		 * independent traits of {@code max} maps onto the edge opposite of the
		 * dependent trait. With {@code max < 1} sparse traits are thus enhanced
		 * without changing their ratios.
		 *
		 * @param max the maximum sum of the independent traits,
		 *            {@code 0 < max <= 1}
		 */
		public void setSimplexRange(double max) {
			setRange(0.0, max, trait1);
			setRange(0.0, max, trait2);
		}

		/**
		 * Check whether the data lies on a simplex, i.e. whether a dependent trait
		 * makes up the remainder of the other traits, see {@link #simplex}.
		 * 
		 * @return {@code true} if the data lies on a simplex
		 */
		public boolean isSimplex() {
			return simplex;
		}

		/**
		 * Get the gradient color for the bins {@code bin0} and {@code bin1}. With a
		 * dependent trait only the triangle {@code bin0 + bin1 <= nGradient} holds
		 * valid colors. Rounding each bin to the nearest integer may overshoot the
		 * edge of the triangle by one, which is corrected here.
		 *
		 * @param bin0 the bin of the first trait
		 * @param bin1 the bin of the second trait
		 * @return the gradient color, or {@link #getFailedColor()} for invalid bins
		 */
		protected T colorOf(int bin0, int bin1) {
			if (bin0 < 0 || bin1 < 0)
				return getFailedColor();
			if (simplex && bin0 + bin1 == nGradient + 1) {
				if (bin0 > bin1)
					bin0--;
				else
					bin1--;
			}
			return gradient[bin0][bin1];
		}

		@Override
		public T translate(double[] data) {
			return colorOf(binOf(data, trait1), binOf(data, trait2));
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong>
		 * <ol>
		 * <li>Two subsequent entries, <code>data[n]</code> and
		 * <code>data[n+1]</code> are converted to the corresponding gradient colors.
		 * This applies, for example, to data from continuous games with multiple
		 * traits. The gradient colors are returned in the <code>color</code> array.
		 * <li>Entries whose value is invalid or lies outside the range of the
		 * gradient are rendered in {@link #getFailedColor()} instead of throwing an
		 * exception or silently reusing whatever color happened to be in
		 * <code>color[n]</code> before; see {@link #binOf}.
		 * </ol>
		 *
		 * @see IBSMCPopulation
		 */
		@Override
		public boolean translate(double[] data, T[] color) {
			int len = color.length;
			int idx = 0;
			for (int n = 0; n < len; n++) {
				color[n] = colorOf(binOf(data[idx], trait1), binOf(data[idx + 1], trait2));
				idx += nTraits;
			}
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong>
		 * <ol>
		 * <li>Each entry in <code>data</code> represents a multi-dimensional trait
		 * value, which is converted to the corresponding gradient color and returned in
		 * the <code>color</code> array. An example are trait densities in PDE models.
		 * <li>Entries whose value is invalid or lies outside the range of the
		 * gradient are rendered in {@link #getFailedColor()} instead of throwing an
		 * exception or silently reusing whatever color happened to be in
		 * <code>color[n]</code> before; see {@link #binOf}. This matters in
		 * particular for ecological models - e.g. with a dependent trait and a
		 * non-constant total density via <code>--deathrate</code> - where density
		 * values are not guaranteed to stay within the calibrated
		 * <code>[min,max]</code> range of the gradient, unlike frequencies in a
		 * replicator-type model.
		 * </ol>
		 *
		 * @see PDE
		 */
		@Override
		public boolean translate(double[][] data, T[] color) {
			int len = color.length;
			for (int n = 0; n < len; n++) {
				double[] datan = data[n];
				color[n] = colorOf(binOf(datan, trait1), binOf(datan, trait2));
			}
			return true;
		}
	}

	/**
	 * Color gradient for <code>N</code> dimensional data with one color for each
	 * dimension. The colors are mixed on the fly with the same rule as the
	 * precomputed colors of {@link Gradient2D}, see
	 * {@link #mixARGB(int, double, Color[], double[], int)}: without a dependent
	 * trait the colors, weighted by the trait values, are added onto the
	 * background, which fills the remainder (if any), and with a dependent trait
	 * its color makes up the remainder of the weighted average on the simplex.
	 * 
	 * @param <T> type of color object: String or
	 *            {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *            MeshLambertMaterial} for GWT and
	 *            {@code java.awt.Color} for JRE
	 * 
	 * @see org.evoludo.simulator.ColorMapCSS ColorMapCSS
	 * @see org.evoludo.simulator.ColorMap3D ColorMap3D
	 * @see Color
	 */
	public static class GradientND<T> extends Gradient2D<T> {

		/**
		 * Reference to trait colors that provide the basis to generate gradient colors.
		 */
		protected Color[] traits;

		/**
		 * The background color, or the color of the dependent trait. The default is
		 * black.
		 */
		Color bg = Color.BLACK;

		/**
		 * The flag to indicate whether the data include a trait that is not shown,
		 * i.e. the dependent trait, whose color, {@link #bg}, makes up the remainder
		 * of the weights on a simplex (see {@link #simplex}), or a trait whose
		 * remainder is filled by the background.
		 */
		private boolean hasDependent = false;

		/**
		 * The indices of the traits in the data, i.e. skipping the dependent trait (if
		 * any).
		 */
		private final int[] index;

		/**
		 * Temporary variable to store the weights of each color component.
		 */
		protected double[] weights;

		/**
		 * The number of entries in the cache of converted colors, see
		 * {@link #translate(double[])}. Must be a power of two.
		 */
		private static final int CACHE_SIZE = 4096;

		/**
		 * The mask to quantize the color components of blended colors to
		 * <code>64</code> levels (six bits). Otherwise the small changes of
		 * continuous traits between updates produce a new color, and hence a costly
		 * conversion, for almost every node in every frame. Gradients with
		 * precomputed colors are similarly quantized, e.g. {@link Gradient2D}.
		 */
		private static final int QUANTIZE = 0xfcfcfcfc;

		/**
		 * The packed {@code 0xAARRGGBB} colors of the entries in
		 * {@link #cacheColors}.
		 */
		private final int[] cacheKeys = new int[CACHE_SIZE];

		/**
		 * Direct-mapped cache of converted colors. Blended colors are converted on
		 * the fly, which, depending on the platform, can be expensive (e.g. a new
		 * WebGL material for every node in every frame). Since neighbouring nodes
		 * and subsequent frames tend to share colors, most conversions are saved. A
		 * collision simply replaces the previous entry, which keeps the memory
		 * bounded.
		 */
		private final T[] cacheColors;

		/**
		 * Construct <code>N</code> dimensional color gradient to represent
		 * <code>N</code> dimensional data values. The colors of each dimension,
		 * <code>colors[i]</code>, weighted by the data values are added on black,
		 * which fills the remainder (if any).
		 * <p>
		 * The default range for mapping data values onto the color gradient is
		 * <code>[0.0, 1.0]</code> in all dimensions.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the colors for each dimension
		 * 
		 * @see #setRange(double, double)
		 * @see #setRange(double[], double[])
		 */
		public GradientND(Platform<T> platform, Color[] colors) {
			this(platform, colors.length);
			traits = Arrays.copyOf(colors, nTraits);
			for (int n = 0; n < nTraits; n++)
				index[n] = n;
		}

		/**
		 * Construct <code>N</code> dimensional color gradient to represent
		 * <code>N</code> dimensional data with a background color other than black.
		 * The colors of each dimension, <code>colors[i]</code>, weighted by the data
		 * values are added on <code>bg</code>, which fills the remainder (if any).
		 * For example, a translucent background
		 * together with equally translucent colors yields translucent mixes.
		 * <p>
		 * The default range for mapping data values onto the color gradient is
		 * <code>[0.0, 1.0]</code> in all dimensions.
		 *
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the colors for the <code>N</code> dimensions
		 * @param bg       the color representing the background
		 * 
		 * @see #setRange(double, double)
		 * @see #setRange(double[], double[])
		 */
		public GradientND(Platform<T> platform, Color[] colors, Color bg) {
			this(platform, colors);
			if (bg != null)
				this.bg = bg;
		}

		/**
		 * Construct <code>N</code> dimensional color gradient to represent
		 * <code>N+1</code> dimensional data values where one data value is dependent on
		 * the other two. This applies, for example, to data based on the replicator
		 * equation and dynamics that unfold on the simplex <code>S<sub>N</sub></code>.
		 * <p>
		 * The index of the dependent trait is <code>idx</code>. It is at its maximum if
		 * all other traits are at their minimum. The colors <code>colors[i]</code> are
		 * averaged, weighted by the data values, with the color of the dependent trait,
		 * <code>colors[idx]</code>, making up the remainder. Data with values that sum
		 * to more than one lie outside the simplex and are rendered in
		 * {@link #getFailedColor()}.
		 * <p>
		 * The default range for mapping data values onto the color gradient is
		 * <code>[0.0, 1.0]</code> in all dimensions.
		 *
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the colors for the <code>N</code> dimensions
		 * @param idx      the index of the dependent trait
		 * 
		 * @see #setRange(double, double)
		 * @see #setRange(double[], double[])
		 */
		public GradientND(Platform<T> platform, Color[] colors, int idx) {
			this(platform, idx < 0 || idx >= colors.length ? colors.length : colors.length - 1);
			traits = new Color[nTraits];
			int trait = 0;
			for (int n = 0; n < colors.length; n++) {
				if (n == idx)
					continue;
				index[trait] = n;
				traits[trait++] = colors[n];
			}
			if (idx >= 0 && idx < colors.length) {
				bg = colors[idx];
				hasDependent = true;
				simplex = true;
			}
		}

		/**
		 * Construct <code>N</code> dimensional color gradient to represent
		 * <code>N+1</code> dimensional data values where the trait {@code skip} is not
		 * shown, e.g. vacant space in ecological models. The colors
		 * <code>colors[i]</code>, weighted by the data values, are added onto the
		 * background {@code bg}, which fills the remainder (if any). Unlike on a
		 * simplex, each trait spans its full range, such that all can be at their
		 * maximum.
		 *
		 * @param platform the platform that converts colors into type {@code T}
		 * @param colors   the colors for the <code>N+1</code> traits
		 * @param skip     the index of the trait that is not shown
		 * @param bg       the background color
		 * 
		 * @see #setRange(double[], double[])
		 */
		public GradientND(Platform<T> platform, Color[] colors, int skip, Color bg) {
			this(platform, colors, skip);
			simplex = false;
			if (bg != null)
				this.bg = bg;
		}

		/**
		 * For internal use only. Allocates memory and sets the default range for
		 * mapping data values onto the color gradient to <code>[0.0, 1.0]</code> in
		 * every dimension.
		 * 
		 * @param platform the platform that converts colors into type {@code T}
		 * @param dim      the dimension of the gradient colors
		 * 
		 * @see #setRange(double, double)
		 */
		protected GradientND(Platform<T> platform, int dim) {
			super(platform, dim, 0);
			weights = new double[nTraits];
			index = new int[nTraits];
			cacheColors = platform.newArray(CACHE_SIZE);
			// map is zero because nGradient is zero; each data value is the weight of
			// its trait's color
			Arrays.fill(map, 1.0);
		}

		/**
		 * Compute the blend weights in {@link #weights} for the trait value
		 * {@code data}, skipping the dependent trait (if any). Returns {@code false} if
		 * any trait value is invalid (<code>NaN</code>) or maps onto a weight outside
		 * <code>[0,1]</code> - e.g. because the value lies outside the calibrated
		 * range - in which case {@link #weights} may be left in an inconsistent,
		 * partially updated state and must not be used.
		 *
		 * @param data the trait value, including the dependent trait (if any)
		 * @return <code>true</code> if all weights are valid
		 */
		protected boolean weightsOf(double[] data) {
			for (int n = 0; n < nTraits; n++) {
				double value = data[index[n]];
				if (!Double.isFinite(value))
					return false;
				double w = (value - min[n]) * map[n];
				// allow for rounding errors, e.g. after scaling, see setSimplexRange
				if (w < 0.0 || w > 1.0 + 1e-8)
					return false;
				weights[n] = Math.min(w, 1.0);
			}
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * The trait values are the weights of the trait colors, scaled by
		 * {@code 1/max}.
		 */
		@Override
		public void setSimplexRange(double max) {
			Arrays.fill(min, 0.0);
			Arrays.fill(map, max > 0.0 ? 1.0 / max : 1.0);
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * The trait values are the weights of the trait colors, scaled to
		 * {@code [0,1]}.
		 */
		@Override
		public void setRange(double min, double max) {
			Arrays.fill(this.min, min);
			Arrays.fill(map, max <= min ? 0.0 : 1.0 / (max - min));
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * The ranges refer to the traits in the data, including the trait not shown
		 * (if any). The trait values are the weights of the trait colors, scaled to
		 * {@code [0,1]}.
		 */
		@Override
		public void setRange(double[] min, double[] max) {
			for (int n = 0; n < nTraits; n++) {
				double minn = min[index[n]];
				double maxn = max[index[n]];
				this.min[n] = minn;
				map[n] = maxn <= minn ? 0.0 : 1.0 / (maxn - minn);
			}
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong>
		 * <ol>
		 * <li><code>N</code> subsequent entries (<code>N+1</code> with a dependent
		 * trait), <code>data[n]</code> through <code>data[n+N]</code>, are converted
		 * to gradient colors on the fly. This
		 * applies, for example, to data from continuous games with <code>N</code>
		 * traits. The gradient colors are returned in the <code>color</code> array.
		 * <li>Invalid or out-of-range entries are rendered in
		 * {@link #getFailedColor()}; see {@link #weightsOf(double[])}.
		 * </ol>
		 *
		 * @see IBSMCPopulation
		 */
		@Override
		@SuppressWarnings("java:S2388") // must dispatch to the overriding subclass, not Gradient2D's lookup table
		public boolean translate(double[] data, T[] color) {
			// the data of each node include the dependent trait (if any)
			int stride = hasDependent ? nTraits + 1 : nTraits;
			double[] datan = new double[stride];
			int len = color.length;
			int idx = 0;
			for (int n = 0; n < len; n++) {
				System.arraycopy(data, idx, datan, 0, stride);
				color[n] = translate(datan);
				idx += stride;
			}
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Implementation:</strong>
		 * <ol>
		 * <li>Each entry in <code>data</code> represents a <code>N</code>-dimensional
		 * trait value, which is converted to gradient colors on the fly and returned in
		 * the <code>color</code> array. An example are trait densities in PDE models.
		 * <li>Invalid or out-of-range entries are rendered in
		 * {@link #getFailedColor()}; see {@link #weightsOf(double[])}.
		 * </ol>
		 *
		 * @see PDE
		 */
		@Override
		@SuppressWarnings("java:S2388") // must dispatch to the overriding subclass, not Gradient2D's lookup table
		public boolean translate(double[][] data, T[] color) {
			int len = color.length;
			for (int n = 0; n < len; n++)
				color[n] = translate(data[n]);
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>GradientND:</strong> colors are blended on the fly, weighted by
		 * {@code data}, without creating intermediate {@link Color} objects. The
		 * converted colors are cached.
		 */
		@Override
		public T translate(double[] data) {
			if (!weightsOf(data))
				return getFailedColor();
			// the background, or the dependent trait, fills the remainder
			double wbg = 1.0;
			for (int n = 0; n < nTraits; n++)
				wbg -= weights[n];
			// outside of simplex (allow for rounding errors)
			if (simplex && wbg < -1e-8)
				return getFailedColor();
			wbg = Math.max(wbg, 0.0);
			int argb = mixARGB(bg.getRGB(), wbg, traits, weights, nTraits) & QUANTIZE;
			// restore full intensity and opacity for the top level
			argb |= (argb >>> 6) & 0x03030303;
			// mix high and low bits; shifts and xor avoid int overflow issues in GWT
			int idx = (argb ^ (argb >>> 10) ^ (argb >>> 20)) & (CACHE_SIZE - 1);
			T color = cacheColors[idx];
			if (color != null && cacheKeys[idx] == argb)
				return color;
			color = platform.convert(argb);
			cacheKeys[idx] = argb;
			cacheColors[idx] = color;
			return color;
		}

		/**
		 * Convert the <code>N</code>-dimensional color map into a 1D gradient with a
		 * total of {@code nIncr} shades. This is useful for coloring schemes that are
		 * based on an aggregate characteristics, such as the distance, instead of the
		 * {@code N}-dimensional data.
		 * 
		 * @param nIncr the total number of color increments
		 * @return the 1D color gradient
		 */
		public Gradient1D<T> toGradient1D(int nIncr) {
			return new Gradient1D<>(platform, traits, nIncr);
		}
	}
}
