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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Random;

import org.evoludo.simulator.ColorMapJRE;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for the GWT-safe {@link Color}. Its semantics follow
 * {@link java.awt.Color}, which serves as the reference.
 */
class ColorTest {

	/**
	 * The number of random colors checked per test.
	 */
	private static final int SAMPLES = 20000;

	/**
	 * Check that the named colors match their AWT counterparts.
	 */
	@Test
	void namedColors() {
		assertSame(java.awt.Color.BLACK, Color.BLACK);
		assertSame(java.awt.Color.DARK_GRAY, Color.DARK_GRAY);
		assertSame(java.awt.Color.GRAY, Color.GRAY);
		assertSame(java.awt.Color.LIGHT_GRAY, Color.LIGHT_GRAY);
		assertSame(java.awt.Color.WHITE, Color.WHITE);
		assertSame(java.awt.Color.RED, Color.RED);
		assertSame(java.awt.Color.GREEN, Color.GREEN);
		assertSame(java.awt.Color.BLUE, Color.BLUE);
		assertSame(java.awt.Color.YELLOW, Color.YELLOW);
		assertSame(java.awt.Color.MAGENTA, Color.MAGENTA);
		assertSame(java.awt.Color.CYAN, Color.CYAN);
		assertSame(java.awt.Color.ORANGE, Color.ORANGE);
		assertSame(java.awt.Color.PINK, Color.PINK);
	}

	/**
	 * Check components, packing, conversion to AWT and {@link Color#darker()} for
	 * random colors against {@link java.awt.Color}.
	 */
	@Test
	void randomColors() {
		Random rng = new Random(42);
		for (int n = 0; n < SAMPLES; n++) {
			int r = rng.nextInt(256);
			int g = rng.nextInt(256);
			int b = rng.nextInt(256);
			int a = rng.nextInt(256);
			// bias towards small components, which brighter() treats specially
			if (n % 4 == 0) {
				r %= 5;
				g %= 5;
				b %= 5;
			}
			Color color = new Color(r, g, b, a);
			java.awt.Color awt = new java.awt.Color(r, g, b, a);
			String msg = color.toString();
			assertEquals(r, color.getRed(), msg);
			assertEquals(g, color.getGreen(), msg);
			assertEquals(b, color.getBlue(), msg);
			assertEquals(a, color.getAlpha(), msg);
			assertEquals(awt.getRGB(), color.getRGB(), msg);
			assertEquals(awt, ColorMapJRE.toAWT(color), msg);
			assertSame(awt.darker(), color.darker());
			// opaque colors from packed components ignore alpha bits
			assertSame(new java.awt.Color(awt.getRGB()), new Color(color.getRGB()));
		}
	}

	/**
	 * Check {@link Color#darker(double)} and {@link Color#brighter(double)}
	 * against mixing with black and white, respectively. Unlike AWT, pure colors
	 * get brighter, too, and the alpha component is preserved.
	 */
	@Test
	void darkerBrighter() {
		assertEquals(new Color(76, 76, 255), Color.BLUE.brighter());
		assertEquals(new Color(76, 76, 76), Color.BLACK.brighter());
		assertEquals(Color.WHITE, Color.WHITE.brighter());
		assertEquals(Color.BLACK, Color.RED.darker(1.0));
		assertEquals(Color.WHITE, Color.RED.brighter(1.0));
		Random rng = new Random(7);
		for (int n = 0; n < SAMPLES; n++) {
			Color color = new Color(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256), rng.nextInt(256));
			double f = rng.nextDouble();
			Color dark = color.darker(f);
			Color bright = color.brighter(f);
			String msg = color + ", f=" + f;
			assertEquals(color.getAlpha(), dark.getAlpha(), msg);
			assertEquals(color.getAlpha(), bright.getAlpha(), msg);
			// same as blending opaque colors with black and white
			Color opaque = color.withAlpha(255);
			assertEquals(opaque.blend(Color.BLACK, 1.0 - f), opaque.darker(f), msg);
			assertEquals((int) (color.getRed() + (255 - color.getRed()) * f), bright.getRed(), msg);
			assertEquals((int) (color.getGreen() + (255 - color.getGreen()) * f), bright.getGreen(), msg);
			assertEquals((int) (color.getBlue() + (255 - color.getBlue()) * f), bright.getBlue(), msg);
			assertSame(new java.awt.Color(color.getRed(), color.getGreen(), color.getBlue()).darker(),
					color.darker().withAlpha(255));
		}
	}

	/**
	 * Check transparency, blending and adding of colors.
	 */
	@Test
	void combineColors() {
		Color color = new Color(10, 20, 30, 40);
		assertEquals(new Color(10, 20, 30, 200), color.withAlpha(200));
		assertEquals(color, color.withAlpha(40));
		Color[] colors = { Color.RED, Color.GREEN };
		Color[] translucent = Color.withAlpha(colors, 100);
		assertEquals(Color.RED, colors[0]);
		assertEquals(new Color(255, 0, 0, 100), translucent[0]);
		assertEquals(new Color(0, 255, 0, 100), translucent[1]);
		assertThrows(IllegalArgumentException.class, () -> color.withAlpha(256));
		// blend rounds down, also alpha
		assertEquals(new Color(127, 0, 127, 127), Color.RED.blend(Color.BLUE.withAlpha(0), 0.5));
		assertEquals(new Color(191, 0, 63), Color.RED.blend(Color.BLUE, 0.75));
		// add saturates
		assertEquals(new Color(255, 255, 0), Color.RED.add(Color.YELLOW));
		assertEquals(Color.BLACK.withAlpha(255), Color.BLACK.withAlpha(200).add(Color.BLACK.withAlpha(100)));
		// weighted blend of several colors
		Color[] rgb = { Color.RED, Color.GREEN, Color.BLUE };
		double[] w = { 0.5, 0.25, 0.25 };
		Color mix = new Color(127, 63, 63);
		assertEquals(mix, Color.blend(rgb, w));
		assertEquals(mix.getRGB(), Color.blendARGB(rgb, w));
		assertEquals(mix, new Color(Color.blendARGB(rgb, w), true));
		assertEquals(Color.WHITE, Color.blend(new Color[] { Color.RED }, w));
		// pairwise and weighted blends agree
		Random rng = new Random(11);
		for (int n = 0; n < SAMPLES; n++) {
			Color one = new Color(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256), rng.nextInt(256));
			Color two = new Color(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256), rng.nextInt(256));
			double x = rng.nextDouble();
			assertEquals(one.blend(two, x), Color.blend(new Color[] { one, two }, new double[] { x, 1.0 - x }),
					one + ", " + two + ", x=" + x);
		}
	}

	/**
	 * Check that all named colors are found by name.
	 */
	@Test
	void forName() {
		assertEquals(Color.LIGHT_GRAY, Color.forName("lightgray"));
		assertEquals(Color.LIGHT_GRAY, Color.forName("Light_Gray"));
		assertNull(Color.forName("light gray"));
		assertNull(Color.forName(null));
		Color[] named = { Color.BLACK, Color.DARK_GRAY, Color.GRAY, Color.LIGHT_GRAY, Color.WHITE, Color.RED,
				Color.GREEN, Color.BLUE, Color.YELLOW, Color.MAGENTA, Color.CYAN, Color.ORANGE, Color.PINK };
		String[] names = { "BLACK", "DARK_GRAY", "GRAY", "LIGHT_GRAY", "WHITE", "RED", "GREEN", "BLUE", "YELLOW",
				"MAGENTA", "CYAN", "ORANGE", "PINK" };
		for (int n = 0; n < named.length; n++)
			assertEquals(named[n], Color.forName(names[n]), names[n]);
	}

	/**
	 * Check that out of range components are rejected.
	 *
	 * @param r the red component
	 * @param g the green component
	 * @param b the blue component
	 * @param a the alpha component
	 */
	@ParameterizedTest
	@CsvSource({ "-1, 0, 0, 0", "0, 256, 0, 0", "0, 0, -5, 0", "0, 0, 0, 300" })
	void rangeCheck(int r, int g, int b, int a) {
		assertThrows(IllegalArgumentException.class, () -> new Color(r, g, b, a));
	}

	/**
	 * Check {@link Color#hsb2rgb(double, double, double)} against
	 * {@link java.awt.Color#HSBtoRGB(float, float, float)}. The arguments are
	 * {@code float}s, such that both receive the same values.
	 */
	@Test
	void hsb2rgb() {
		Random rng = new Random(4711);
		float[] special = { 0f, 1f / 6f, 0.5f, 5f / 6f, 1f, 1.25f, -0.25f };
		for (float h : special)
			assertEquals(java.awt.Color.HSBtoRGB(h, 1f, 1f), Color.hsb2rgb(h, 1.0, 1.0), "h=" + h);
		for (int n = 0; n < SAMPLES; n++) {
			float h = rng.nextFloat() * 3f - 1f;
			float s = n % 10 == 0 ? 0f : rng.nextFloat();
			float v = rng.nextFloat();
			assertSameComponents(java.awt.Color.HSBtoRGB(h, s, v), Color.hsb2rgb(h, s, v),
					"h=" + h + ", s=" + s + ", b=" + v);
		}
	}

	/**
	 * Check equality, hash codes and the conversion of {@code null}.
	 */
	@Test
	void equalsAndHashCode() {
		Color one = new Color(10, 20, 30, 40);
		Color two = new Color(10, 20, 30, 40);
		assertEquals(one, two);
		assertEquals(one.hashCode(), two.hashCode());
		assertNotEquals(one, new Color(10, 20, 30));
		assertNotEquals(one, null);
		assertNotEquals(one, new java.awt.Color(10, 20, 30, 40));
		assertEquals(one, new Color(one.getRGB(), true));
		assertEquals(new Color(10, 20, 30), new Color(one.getRGB(), false));
		assertNull(ColorMapJRE.toAWT((Color) null));
		assertNull(ColorMapJRE.toAWT((Color[]) null));
	}

	/**
	 * Check that {@link CLOParser#parseColor(String)} yields the expected colors.
	 *
	 * @param spec     the color specification to parse
	 * @param expected the expected color as {@code 0xAARRGGBB}, or {@code 0} if
	 *                 parsing should fail
	 */
	@ParameterizedTest
	@CsvSource({
			"red, 0xffff0000",
			"LightGray, 0xffc0c0c0",
			"DARK_GRAY, 0xff404040",
			"#f80, 0xffff8800",
			"#10203040, 0x40102030",
			"(128), 0xff808080",
			"'(1,2,3)', 0xff010203",
			"'(1,2,3,4)', 0x04010203",
			"'(1,2,300)', 0",
			"nocolor, 0" })
	void parseColor(String spec, String expected) {
		int argb = Integer.parseUnsignedInt(expected.substring(expected.startsWith("0x") ? 2 : 0), 16);
		Color color = CLOParser.parseColor(spec);
		if (argb == 0)
			assertNull(color, spec);
		else
			assertEquals(new Color(argb >>> 16 & 0xff, argb >>> 8 & 0xff, argb & 0xff, argb >>> 24), color, spec);
	}

	/**
	 * Assert that {@code color} has the same components as the AWT color
	 * {@code expected}.
	 *
	 * @param expected the reference color
	 * @param color    the color to check
	 */
	private static void assertSame(java.awt.Color expected, Color color) {
		assertEquals(expected.getRGB(), color.getRGB(), "expected " + expected + " but was " + color);
	}

	/**
	 * Assert that the packed components {@code expected} and {@code actual}
	 * differ by at most one in each component. {@link java.awt.Color} computes in
	 * {@code float} and {@link Color} in {@code double}, which may round
	 * differently when a component is close to a half-integer.
	 *
	 * @param expected the reference components
	 * @param actual   the components to check
	 * @param msg      the message for failures
	 */
	private static void assertSameComponents(int expected, int actual, String msg) {
		for (int shift = 0; shift < 32; shift += 8) {
			int diff = Math.abs(((expected >>> shift) & 0xff) - ((actual >>> shift) & 0xff));
			if (diff > 1)
				assertEquals(Integer.toHexString(expected), Integer.toHexString(actual), msg);
		}
	}
}
