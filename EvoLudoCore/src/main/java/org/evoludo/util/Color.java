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

package org.evoludo.util;

/**
 * Immutable sRGB color with an alpha channel, for use in both the JRE and GWT.
 * GWT does not support {@code java.awt.Color}. This class offers the small
 * subset of its functionality that EvoLudo needs, with the same semantics:
 * components range from {@code 0} to {@code 255}, an alpha of {@code 255} is
 * fully opaque, and {@link #getRGB()} packs the components as
 * {@code 0xAARRGGBB}. Each platform converts colors into its native
 * representation, CSS strings in the browser and {@code java.awt.Color} in the
 * JRE.
 * <p>
 * Unlike AWT, {@link #brighter()} and {@link #darker()} mix colors with white
 * and black, respectively, such that pure colors get brighter, too. Colors can
 * also be blended, added and given a different transparency. All arithmetic is
 * done in {@code int} or {@code double}, which suits GWT. For drawing many
 * colors, e.g. blended colors for every node of a population, the packed
 * {@code 0xAARRGGBB} variant {@link #blendARGB(Color[], double[])} avoids the
 * creation of intermediate {@code Color} objects.
 *
 * @author Christoph Hauert
 *
 * @see org.evoludo.simulator.ColorMap#color2Color(Color)
 */
public final class Color {

	/**
	 * Alpha component of opaque colors.
	 */
	public static final int OPAQUE = 255;

	/**
	 * Alpha component of slightly translucent colors, e.g. for the nodes of
	 * populations such that overlapping nodes and links remain discernible.
	 */
	public static final int TRANSLUCENT = 220;

	/**
	 * Alpha component of semi-transparent colors, e.g. to distinguish variants of
	 * colors that are shown together with their opaque originals.
	 */
	public static final int SEMI_TRANSPARENT = 150;

	/**
	 * Alpha component of faint colors, e.g. for markers that should stay in the
	 * background.
	 */
	public static final int FAINT = 100;

	/**
	 * The color black, {@code (0, 0, 0)}.
	 */
	public static final Color BLACK = new Color(0, 0, 0);

	/**
	 * The color dark gray, {@code (64, 64, 64)}.
	 */
	public static final Color DARK_GRAY = new Color(64, 64, 64);

	/**
	 * The color gray, {@code (128, 128, 128)}.
	 */
	public static final Color GRAY = new Color(128, 128, 128);

	/**
	 * The color light gray, {@code (192, 192, 192)}.
	 */
	public static final Color LIGHT_GRAY = new Color(192, 192, 192);

	/**
	 * The color white, {@code (255, 255, 255)}.
	 */
	public static final Color WHITE = new Color(255, 255, 255);

	/**
	 * The color red, {@code (255, 0, 0)}.
	 */
	public static final Color RED = new Color(255, 0, 0);

	/**
	 * The color green, {@code (0, 255, 0)}.
	 */
	public static final Color GREEN = new Color(0, 255, 0);

	/**
	 * The color blue, {@code (0, 0, 255)}.
	 */
	public static final Color BLUE = new Color(0, 0, 255);

	/**
	 * The color yellow, {@code (255, 255, 0)}.
	 */
	public static final Color YELLOW = new Color(255, 255, 0);

	/**
	 * The color magenta, {@code (255, 0, 255)}.
	 */
	public static final Color MAGENTA = new Color(255, 0, 255);

	/**
	 * The color cyan, {@code (0, 255, 255)}.
	 */
	public static final Color CYAN = new Color(0, 255, 255);

	/**
	 * The color orange, {@code (255, 200, 0)}.
	 */
	public static final Color ORANGE = new Color(255, 200, 0);

	/**
	 * The color pink, {@code (255, 175, 175)}.
	 */
	public static final Color PINK = new Color(255, 175, 175);

	/**
	 * The fully transparent color, {@code (0, 0, 0, 0)}.
	 */
	public static final Color TRANSPARENT = new Color(0, 0, 0, 0);

	/**
	 * The fraction of black or white mixed in by {@link #darker()} and
	 * {@link #brighter()}, respectively. For {@link #darker()} this is the same
	 * as for {@code java.awt.Color}.
	 */
	private static final double SHADE = 0.3;

	/**
	 * The color components packed as {@code 0xAARRGGBB}.
	 */
	private final int argb;

	/**
	 * Create an opaque color from its red, green and blue components.
	 *
	 * @param red   the red component, {@code 0}&ndash;{@code 255}
	 * @param green the green component, {@code 0}&ndash;{@code 255}
	 * @param blue  the blue component, {@code 0}&ndash;{@code 255}
	 * @throws IllegalArgumentException if any component is out of range
	 */
	public Color(int red, int green, int blue) {
		this(red, green, blue, OPAQUE);
	}

	/**
	 * Create a color from its red, green, blue and alpha components.
	 *
	 * @param red   the red component, {@code 0}&ndash;{@code 255}
	 * @param green the green component, {@code 0}&ndash;{@code 255}
	 * @param blue  the blue component, {@code 0}&ndash;{@code 255}
	 * @param alpha the alpha component, {@code 0} (transparent) to {@code 255}
	 *              (opaque)
	 * @throws IllegalArgumentException if any component is out of range
	 */
	public Color(int red, int green, int blue, int alpha) {
		checkRange(red, "red");
		checkRange(green, "green");
		checkRange(blue, "blue");
		checkRange(alpha, "alpha");
		argb = (alpha << 24) | (red << 16) | (green << 8) | blue;
	}

	/**
	 * Create an opaque color from the components packed as {@code 0xRRGGBB}. Any
	 * alpha bits are ignored.
	 *
	 * @param rgb the packed red, green and blue components
	 *
	 * @see #hsb2rgb(double, double, double)
	 */
	public Color(int rgb) {
		this(rgb, false);
	}

	/**
	 * Create a color from the components packed as {@code 0xAARRGGBB}, or as
	 * {@code 0xRRGGBB} for an opaque color if {@code hasAlpha} is {@code false}.
	 *
	 * @param argb     the packed components
	 * @param hasAlpha {@code true} if {@code argb} includes the alpha component
	 *
	 * @see #getRGB()
	 * @see #blendARGB(Color[], double[])
	 */
	public Color(int argb, boolean hasAlpha) {
		this.argb = hasAlpha ? argb : 0xff000000 | argb;
	}

	/**
	 * Check that the color component {@code value} lies in
	 * {@code 0}&ndash;{@code 255}.
	 *
	 * @param value the component to check
	 * @param name  the name of the component for the error message
	 * @throws IllegalArgumentException if {@code value} is out of range
	 */
	private static void checkRange(int value, String name) {
		if (value < 0 || value > 255)
			throw new IllegalArgumentException("color component " + name + " out of range: " + value);
	}

	/**
	 * Get the named color {@code name}, e.g. {@code "red"} for {@link #RED} or
	 * {@code "lightgray"} for {@link #LIGHT_GRAY}. Case and underscores are
	 * ignored, such that {@code "LIGHT_GRAY"} works, too.
	 *
	 * @param name the name of the color
	 * @return the named color, or {@code null} if {@code name} is not one of the
	 *         named colors
	 */
	public static Color forName(String name) {
		if (name == null)
			return null;
		switch (name.replace("_", "").toLowerCase()) {
			case "black":
				return BLACK;
			case "darkgray":
				return DARK_GRAY;
			case "gray":
				return GRAY;
			case "lightgray":
				return LIGHT_GRAY;
			case "white":
				return WHITE;
			case "red":
				return RED;
			case "green":
				return GREEN;
			case "blue":
				return BLUE;
			case "yellow":
				return YELLOW;
			case "magenta":
				return MAGENTA;
			case "cyan":
				return CYAN;
			case "orange":
				return ORANGE;
			case "pink":
				return PINK;
			default:
				return null;
		}
	}

	/**
	 * Get the red component.
	 *
	 * @return the red component, {@code 0}&ndash;{@code 255}
	 */
	public int getRed() {
		return (argb >> 16) & 0xff;
	}

	/**
	 * Get the green component.
	 *
	 * @return the green component, {@code 0}&ndash;{@code 255}
	 */
	public int getGreen() {
		return (argb >> 8) & 0xff;
	}

	/**
	 * Get the blue component.
	 *
	 * @return the blue component, {@code 0}&ndash;{@code 255}
	 */
	public int getBlue() {
		return argb & 0xff;
	}

	/**
	 * Get the alpha component.
	 *
	 * @return the alpha component, {@code 0} (transparent) to {@code 255} (opaque)
	 */
	public int getAlpha() {
		return (argb >>> 24) & 0xff;
	}

	/**
	 * Get the components packed as {@code 0xAARRGGBB}.
	 *
	 * @return the packed components
	 */
	public int getRGB() {
		return argb;
	}

	/**
	 * Create a copy of this color with the alpha component {@code alpha}.
	 *
	 * @param alpha the alpha component, {@code 0} (transparent) to {@code 255}
	 *              (opaque)
	 * @return the color with alpha component {@code alpha}
	 * @throws IllegalArgumentException if {@code alpha} is out of range
	 */
	public Color withAlpha(int alpha) {
		checkRange(alpha, "alpha");
		if (alpha == getAlpha())
			return this;
		return new Color((alpha << 24) | (argb & 0xffffff), true);
	}

	/**
	 * Create copies of all {@code colors} with the alpha component {@code alpha}.
	 * The array {@code colors} remains unchanged.
	 *
	 * @param colors the colors to copy
	 * @param alpha  the alpha component, {@code 0} (transparent) to {@code 255}
	 *               (opaque)
	 * @return the new array of colors with alpha component {@code alpha}
	 * @throws IllegalArgumentException if {@code alpha} is out of range
	 *
	 * @see #withAlpha(int)
	 */
	public static Color[] withAlpha(Color[] colors, int alpha) {
		Color[] translucent = new Color[colors.length];
		for (int n = 0; n < colors.length; n++)
			translucent[n] = colors[n].withAlpha(alpha);
		return translucent;
	}

	/**
	 * Create a darker version of this color by mixing in a fraction {@code 0.3} of
	 * black, i.e. scaling the red, green and blue components by {@code 0.7}. The
	 * result is the same as for {@code java.awt.Color#darker()}.
	 *
	 * @return the darker color
	 *
	 * @see #darker(double)
	 * @see #brighter()
	 */
	public Color darker() {
		return darker(SHADE);
	}

	/**
	 * Create a darker version of this color by mixing in a fraction
	 * {@code black} of black. The alpha component is preserved.
	 *
	 * @param black the fraction of black, {@code 0} (unchanged) to {@code 1}
	 *              (black)
	 * @return the darker color
	 *
	 * @see #brighter(double)
	 */
	public Color darker(double black) {
		double scale = 1.0 - black;
		return new Color(argb & 0xff000000 | clamp(getRed() * scale) << 16 | clamp(getGreen() * scale) << 8
				| clamp(getBlue() * scale), true);
	}

	/**
	 * Create a brighter version of this color by mixing in a fraction {@code 0.3}
	 * of white. Unlike {@code java.awt.Color#brighter()}, this works for pure
	 * colors such as {@link #BLUE}, too.
	 *
	 * @return the brighter color
	 *
	 * @see #brighter(double)
	 * @see #darker()
	 */
	public Color brighter() {
		return brighter(SHADE);
	}

	/**
	 * Create a brighter version of this color by mixing in a fraction
	 * {@code white} of white. The alpha component is preserved.
	 *
	 * @param white the fraction of white, {@code 0} (unchanged) to {@code 1}
	 *              (white)
	 * @return the brighter color
	 *
	 * @see #darker(double)
	 */
	public Color brighter(double white) {
		int red = getRed();
		int green = getGreen();
		int blue = getBlue();
		return new Color(argb & 0xff000000 | clamp(red + (255 - red) * white) << 16
				| clamp(green + (255 - green) * white) << 8 | clamp(blue + (255 - blue) * white), true);
	}

	/**
	 * Blend this color with {@code other}, including the alpha components. The
	 * components of the result are {@code weight * this + (1 - weight) * other},
	 * rounded down.
	 *
	 * @param other  the color to blend with
	 * @param weight the weight of this color, {@code 0}&ndash;{@code 1}
	 * @return the blended color
	 *
	 * @see #blend(Color[], double[])
	 */
	public Color blend(Color other, double weight) {
		double w = 1.0 - weight;
		return new Color(pack(weight * getAlpha() + w * other.getAlpha(), weight * getRed() + w * other.getRed(),
				weight * getGreen() + w * other.getGreen(), weight * getBlue() + w * other.getBlue()), true);
	}

	/**
	 * Blend {@code colors} with {@code weights}, including the alpha components.
	 * The weights are assumed to be normalized.
	 *
	 * @param colors  the colors to blend
	 * @param weights the weights of the colors
	 * @return the blended color, or {@link #WHITE} if there are fewer colors than
	 *         weights
	 *
	 * @see #blendARGB(Color[], double[])
	 */
	public static Color blend(Color[] colors, double[] weights) {
		if (colors.length < weights.length)
			return WHITE;
		return new Color(blendARGB(colors, weights), true);
	}

	/**
	 * Blend {@code colors} with {@code weights}, including the alpha components,
	 * and return the result packed as {@code 0xAARRGGBB}. The components are the
	 * weighted sums of the components of {@code colors}, rounded down and capped
	 * at {@code 255}. The weights are assumed to be normalized. This variant
	 * avoids creating a {@code Color} object, e.g. when blending colors for every
	 * node of a population.
	 *
	 * @param colors  the colors to blend
	 * @param weights the weights of the colors
	 * @return the packed components of the blended color
	 * @throws ArrayIndexOutOfBoundsException if there are fewer colors than weights
	 *
	 * @see #blend(Color[], double[])
	 * @see #Color(int, boolean)
	 */
	public static int blendARGB(Color[] colors, double[] weights) {
		double alpha = 0.0;
		double red = 0.0;
		double green = 0.0;
		double blue = 0.0;
		for (int n = 0; n < weights.length; n++) {
			double w = weights[n];
			int c = colors[n].argb;
			alpha += w * (c >>> 24);
			red += w * ((c >> 16) & 0xff);
			green += w * ((c >> 8) & 0xff);
			blue += w * (c & 0xff);
		}
		return pack(alpha, red, green, blue);
	}

	/**
	 * Add {@code other} to this color. Each component of the result, including
	 * alpha, is the sum of the components, capped at {@code 255}.
	 *
	 * @param other the color to add
	 * @return the sum of the colors
	 */
	public Color add(Color other) {
		return new Color(pack(getAlpha() + other.getAlpha(), getRed() + other.getRed(),
				getGreen() + other.getGreen(), getBlue() + other.getBlue()), true);
	}

	/**
	 * Pack the components into {@code 0xAARRGGBB}. Each component is rounded
	 * down and clamped to {@code 0}&ndash;{@code 255}.
	 *
	 * @param alpha the alpha component
	 * @param red   the red component
	 * @param green the green component
	 * @param blue  the blue component
	 * @return the packed components
	 */
	private static int pack(double alpha, double red, double green, double blue) {
		return clamp(alpha) << 24 | clamp(red) << 16 | clamp(green) << 8 | clamp(blue);
	}

	/**
	 * Pack the non-negative components into {@code 0xAARRGGBB}. Each component
	 * is capped at {@code 255}.
	 *
	 * @param alpha the alpha component
	 * @param red   the red component
	 * @param green the green component
	 * @param blue  the blue component
	 * @return the packed components
	 */
	private static int pack(int alpha, int red, int green, int blue) {
		return Math.min(alpha, 255) << 24 | Math.min(red, 255) << 16 | Math.min(green, 255) << 8
				| Math.min(blue, 255);
	}

	/**
	 * Round the color component {@code value} down and clamp it to
	 * {@code 0}&ndash;{@code 255}.
	 *
	 * @param value the component
	 * @return the clamped component
	 */
	private static int clamp(double value) {
		if (value >= 255.0)
			return 255;
		if (value <= 0.0)
			return 0;
		return (int) value;
	}

	/**
	 * Convert a color from the HSB (hue, saturation, brightness) model to packed
	 * opaque RGB components, {@code 0xFFRRGGBB}.
	 *
	 * @param hue        the hue as a fraction of the color circle; only the
	 *                   fractional part is used, such that {@code 0} and
	 *                   {@code 1} both refer to red
	 * @param saturation the saturation, {@code 0}&ndash;{@code 1}
	 * @param brightness the brightness, {@code 0}&ndash;{@code 1}
	 * @return the packed RGB components
	 *
	 * @see #Color(int)
	 */
	public static int hsb2rgb(double hue, double saturation, double brightness) {
		double max = brightness;
		double red = max;
		double green = max;
		double blue = max;
		if (saturation > 0.0) {
			double h6 = (hue - Math.floor(hue)) * 6.0;
			int sector = (int) Math.floor(h6);
			double frac = h6 - sector;
			double min = max * (1.0 - saturation);
			double falling = max * (1.0 - saturation * frac);
			double rising = max * (1.0 - saturation * (1.0 - frac));
			switch (sector) {
				case 0:
					green = rising;
					blue = min;
					break;
				case 1:
					red = falling;
					blue = min;
					break;
				case 2:
					red = min;
					blue = rising;
					break;
				case 3:
					red = min;
					green = falling;
					break;
				case 4:
					red = rising;
					green = min;
					break;
				default:
					green = min;
					blue = falling;
					break;
			}
		}
		return 0xff000000 | (toByte(red) << 16) | (toByte(green) << 8) | toByte(blue);
	}

	/**
	 * Convert the color intensity {@code value} in {@code 0}&ndash;{@code 1} to
	 * the nearest integer in {@code 0}&ndash;{@code 255}.
	 *
	 * @param value the intensity
	 * @return the color component
	 */
	private static int toByte(double value) {
		return Math.max(0, Math.min(255, (int) (value * 255.0 + 0.5)));
	}

	@Override
	public boolean equals(Object obj) {
		return obj instanceof Color && ((Color) obj).argb == argb;
	}

	@Override
	public int hashCode() {
		return argb;
	}

	@Override
	public String toString() {
		return "Color[r=" + getRed() + ",g=" + getGreen() + ",b=" + getBlue() + ",a=" + getAlpha() + "]";
	}
}
