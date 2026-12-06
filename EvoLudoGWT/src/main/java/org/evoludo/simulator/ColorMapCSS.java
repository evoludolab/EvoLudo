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

import org.evoludo.util.CLOParser;
import org.evoludo.util.Color;
import org.evoludo.util.Formatter;

/**
 * The platform for mapping data onto CSS colors for 2D visualizations using the
 * HTML5 <code>canvas</code> element, together with utility methods for CSS
 * colors. The color maps themselves are platform agnostic:
 * <dl>
 * <dt>{@link ColorMap.Index}</dt>
 * <dd>Associates integer indices with colors.</dd>
 * <dt>{@link ColorMap.Gradient1D}</dt>
 * <dd>One dimensional color gradient spanning two or more colors.</dd>
 * <dt>{@link ColorMap.Hue}</dt>
 * <dd>Special case of <code>Gradient1D</code> where the gradient follows the
 * color hue.</dd>
 * <dt>{@link ColorMap.Gradient2D}</dt>
 * <dd>Two dimensional gradient with each dimension represented by one
 * color.</dd>
 * <dt>{@link ColorMap.GradientND}</dt>
 * <dd>Multi-dimensional gradient spanned by an identical number of colors</dd>
 * </dl>
 * For example, {@code new ColorMap.Index<>(ColorMapCSS.PLATFORM, colors)}
 * creates an index color map for CSS colors.
 * 
 * @author Christoph Hauert
 */
public final class ColorMapCSS {

	/**
	 * The two digit, lower case hexadecimal representations of the numbers
	 * <code>0-255</code>.
	 */
	private static final String[] HEX = new String[256];

	/**
	 * The CSS representations of the alpha (transparency) values
	 * <code>0-255</code> as numbers in <code>[0,1]</code> with up to three
	 * decimals.
	 */
	private static final String[] ALPHA = new String[256];

	static {
		String digits = "0123456789abcdef";
		for (int n = 0; n < 256; n++) {
			HEX[n] = new String(new char[] { digits.charAt(n >> 4), digits.charAt(n & 0xf) });
			ALPHA[n] = Formatter.format(n * ColorMap.INV255, 3);
		}
	}

	/**
	 * The platform for CSS color strings.
	 */
	public static final ColorMap.Platform<String> PLATFORM = new ColorMap.Platform<String>() {

		@Override
		public String convert(int argb) {
			return ARGB2Css(argb);
		}

		@Override
		public String[] newArray(int size) {
			return new String[size];
		}

		@Override
		public String[][] newArray(int rows, int cols) {
			return new String[rows][cols];
		}
	};

	/**
	 * Private constructor: utility class with static members only.
	 */
	private ColorMapCSS() {
	}

	/**
	 * Convert Color to CSS style string. For colors with transparency, the output
	 * is of the form <code>rgba(<span style="color:red;">r</span>, 
	 * <span style="color:green;">g</span>, 
	 * <span style="color:blue;">b</span>, a)</code>, where
	 * <code><span style="color:red;">r</span>, 
	 * <span style="color:green;">g</span>, 
	 * <span style="color:blue;">b</span></code>, and <code>a</code> refer to the
	 * red, green, blue and alpha (transparency) components. Without transparency
	 * the output is of the form
	 * <code>#<span style="color:red;">rr</span><span style=
	 * "color:green;">gg</span><span style="color:blue;">bb</span></code>, where
	 * <code><span style="color:red;">rr</span>, <span style=
	 * "color:green;">gg</span></code>, and
	 * <code><span style="color:blue;">bb</span></code> are the hexadecimal
	 * representation of the red, green and blue components, respectively.
	 * 
	 * @param color the color to convert
	 * @return CSS color string
	 * 
	 * @see #ARGB2Css(int)
	 */
	public static String Color2Css(Color color) {
		return ARGB2Css(color.getRGB());
	}

	/**
	 * Convert an array of Color's to an array of CSS style strings.
	 * 
	 * @param colors the array of Color's to convert
	 * @return array of CSS color strings
	 * 
	 * @see #Color2Css(Color)
	 */
	public static String[] Color2Css(Color[] colors) {
		int nColors = colors.length;
		String[] css = new String[nColors];
		for (int n = 0; n < nColors; n++)
			css[n] = Color2Css(colors[n]);
		return css;
	}

	/**
	 * Convert the packed color {@code argb} to a CSS style string, see
	 * {@link #Color2Css(Color)}. The color components are looked up in
	 * precomputed tables, which makes this cheap enough to be called for every
	 * node in every frame.
	 * 
	 * @param argb the color packed as {@code 0xAARRGGBB}
	 * @return CSS color string
	 */
	public static String ARGB2Css(int argb) {
		return RGBA2Css((argb >> 16) & 0xff, (argb >> 8) & 0xff, argb & 0xff, argb >>> 24);
	}

	/**
	 * Convert the four components of a 32bit color,
	 * <code><span style="color:red;">r</span>, <span style=
	 * "color:green;">g</span>, <span style="color:blue;">b</span></code>, and
	 * <code>a</code> to a CSS color style. Opaque colors are converted with
	 * {@link #RGB2Css(int, int, int)}.
	 * 
	 * @param r the red component <code>0-255</code>
	 * @param g the green component <code>0-255</code>
	 * @param b the blue component <code>0-255</code>
	 * @param a the alpha (transparency) component <code>0-255</code>
	 * @return CSS color string <code>rgba(<span style="color:red;">r</span>, 
	 * 		   <span style="color:green;">g</span>, 
	 * 		   <span style="color:blue;">b</span>, a)</code>
	 */
	public static String RGBA2Css(int r, int g, int b, int a) {
		if (a == Color.OPAQUE)
			return RGB2Css(r, g, b);
		return "rgba(" + r + "," + g + "," + b + "," + ALPHA[a] + ")";
	}

	/**
	 * Convert the three components of a 24bit color,
	 * <code><span style="color:red;">r</span>, <span style=
	 * "color:green;">g</span></code>, and
	 * <code><span style="color:blue;">b</span></code> to a CSS color style.
	 * 
	 * @param r the red component <code>0-255</code>
	 * @param g the green component <code>0-255</code>
	 * @param b the blue component <code>0-255</code>
	 * @return CSS color string <code>#<span style="color:red;">rr</span><span 
	 * 		   style="color:green;">gg</span><span 
	 * 		   style="color:blue;">bb</span></code>
	 */
	public static String RGB2Css(int r, int g, int b) {
		return "#" + HEX[r] + HEX[g] + HEX[b];
	}

	/**
	 * Compute the relative luminance of {@code color}.
	 * <p>
	 * Colors with transparency are composited over white before computing
	 * luminance.
	 *
	 * @param color the color
	 * @return relative luminance in {@code [0,1]}
	 */
	public static double luminance(Color color) {
		if (color == null)
			return 1.0;
		return luminance(new double[] { color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha() });
	}

	/**
	 * Compute the relative luminance of the CSS color string {@code color}.
	 *
	 * @param color the CSS color string
	 * @return relative luminance in {@code [0,1]}
	 */
	public static double luminance(String color) {
		return luminance(CLOParser.parseColor(color));
	}

	/**
	 * Compute the relative luminance of the color components in {@code color}.
	 * <p>
	 * The array is interpreted as RGB or RGBA in {@code [0,255]}. If an alpha
	 * channel is present it is composited over white before computing luminance.
	 *
	 * @param color the RGB or RGBA channels
	 * @return relative luminance in {@code [0,1]}
	 */
	public static double luminance(double[] color) {
		if (color == null || color.length < 3)
			return 1.0;
		double alpha = (color.length > 3 ? color[3] : 255.0) * ColorMap.INV255;
		double red = (alpha * color[0] + (1.0 - alpha) * 255.0) * ColorMap.INV255;
		double green = (alpha * color[1] + (1.0 - alpha) * 255.0) * ColorMap.INV255;
		double blue = (alpha * color[2] + (1.0 - alpha) * 255.0) * ColorMap.INV255;
		return 0.2126 * sRGBChannel2Intensity(red) + 0.7152 * sRGBChannel2Intensity(green)
				+ 0.0722 * sRGBChannel2Intensity(blue);
	}

	/**
	 * Convert a gamma-encoded color component to linear light.
	 *
	 * @param value the channel value in {@code [0,1]}
	 * @return linearized channel value
	 */
	private static double sRGBChannel2Intensity(double value) {
		return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}
}
