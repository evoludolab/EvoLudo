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

import thothbot.parallax.core.shared.materials.MeshLambertMaterial;
import thothbot.parallax.core.shared.math.Color;

/**
 * The platform for mapping data onto WebGL materials for 3D visualizations,
 * together with utility methods for WebGL colors. The color maps themselves are
 * platform agnostic:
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
 * For example, {@code new ColorMap.Index<>(ColorMap3D.PLATFORM, colors)}
 * creates an index color map for WebGL materials.
 * <p>
 * <strong>Important:</strong> the Parallax library provides access to WebGL
 * technology directly from GWT. The following code is compliant with Parallax
 * version 1.6. Unfortunately, colors are handled differently in the two
 * frameworks. In particular, {@link org.evoludo.util.Color} and
 * thothbot.parallax.core.shared.math.Color are incompatible. In the following
 * any reference to Color refers to the WebGL version, while references to
 * EvoLudo's colors use the fully qualified name, org.evoludo.util.Color.
 * 
 * @author Christoph Hauert
 * 
 * @see <a href="https://github.com/thothbot/parallax">Github: Parallax, Java 3D
 *      SDK</a>
 */
public final class ColorMap3D {

	/**
	 * The platform for WebGL materials.
	 */
	public static final ColorMap.Platform<MeshLambertMaterial> PLATFORM = new ColorMap.Platform<MeshLambertMaterial>() {

		@Override
		public MeshLambertMaterial convert(int argb) {
			return ARGB2Material(argb);
		}

		@Override
		public MeshLambertMaterial[] newArray(int size) {
			return new MeshLambertMaterial[size];
		}

		@Override
		public MeshLambertMaterial[][] newArray(int rows, int cols) {
			return new MeshLambertMaterial[rows][cols];
		}
	};

	/**
	 * Private constructor: utility class with static members only.
	 */
	private ColorMap3D() {
	}

	/**
	 * The color black.
	 */
	public static final Color BLACK = Color2Color(org.evoludo.util.Color.BLACK);

	/**
	 * The color of undirected links. A very dark grey keeps the links visible
	 * against black node/link accents without pulling too much attention.
	 */
	public static final Color UNDIRECTED = Color2Color(new org.evoludo.util.Color(0x10, 0x10, 0x10));

	/**
	 * The baseline color of directed links.
	 */
	public static final Color DIRECTED = Color2Color(org.evoludo.util.Color.GRAY);

	/**
	 * The color of directed links at the origin. Directed link gradients start at
	 * black to avoid coupling to the undirected link palette.
	 */
	public static final Color DIRECTED_SRC = BLACK;

	/**
	 * The color of directed links at the destination. Directed link gradients fade
	 * to grey at the arrow target.
	 */
	public static final Color DIRECTED_DST = Color2Color(org.evoludo.util.Color.GRAY);

	/**
	 * Convert an org.evoludo.util.Color object to a Parallax Color object.
	 * 
	 * @param color the org.evoludo.util.Color
	 * @return the corresponding thothbot.parallax.core.shared.math.Color
	 */
	public static Color Color2Color(org.evoludo.util.Color color) {
		return new Color(color.getRGB());
	}

	/**
	 * Convert <span style="color:red;">red</span>,
	 * <span style="color:green;">green</span>,
	 * <span style="color:blue;">blue</span> to a WebGL Color object.
	 *
	 * @param r the <span style="color:red;">red</span> component of the color in
	 *          <code>[0.0, 1.0]</code>
	 * @param g the <span style="color:green;">green</span> component of the color
	 *          in <code>[0.0, 1.0]</code>
	 * @param b the <span style="color:blue;">blue</span> component of the color in
	 *          <code>[0.0, 1.0]</code>
	 * @return the corresponding thothbot.parallax.core.shared.math.Color object
	 */
	public static Color Color2Color(double r, double g, double b) {
		Color color = new Color();
		color.setRGB(r, g, b);
		return color;
	}

	/**
	 * Helper constant: the factor to derive darker shades of a color.
	 * 
	 * @see org.evoludo.util.Color
	 */
	private static final double FACTOR = 0.7;

	/**
	 * Convert <span style="color:red;">red</span>,
	 * <span style="color:green;">green</span>,
	 * <span style="color:blue;">blue</span> and transparency values (RGBA) to a
	 * WebGL Material object.
	 *
	 * @param r the <span style="color:red;">red</span> component of the color in
	 *          <code>[0.0, 1.0]</code>
	 * @param g the <span style="color:green;">green</span> component of the color
	 *          in <code>[0.0, 1.0]</code>
	 * @param b the <span style="color:blue;">blue</span> component of the color in
	 *          <code>[0.0, 1.0]</code>
	 * @param a the transparency (alpha) component of the color in
	 *          <code>[0.0, 1.0]</code>
	 * @return the Material object for non-shiny surfaces representing the RGB value
	 *         with transparency (if applicable)
	 * 
	 * @see org.evoludo.util.Color#darker()
	 */
	public static MeshLambertMaterial Color2Material(double r, double g, double b, double a) {
		MeshLambertMaterial material = new MeshLambertMaterial();
		material.setColor(Color2Color(r, g, b));
		// manually derive darker shade of color
		material.setAmbient(Color2Color(r * FACTOR, g * FACTOR, b * FACTOR));
		if (a < 1.0) {
			material.setTransparent(true);
			material.setOpacity(a);
		}
		return material;
	}

	/**
	 * Convert an org.evoludo.util.Color to a WebGL Material object. In order to
	 * enhance 3D effects the ambient color is set to <code>color.darker()</code>.
	 *
	 * @param color the org.evoludo.util.Color
	 * @return the Material object for non-shiny surfaces with <code>color</code>
	 *         and transparency (if applicable)
	 */
	public static MeshLambertMaterial Color2Material(org.evoludo.util.Color color) {
		return ARGB2Material(color.getRGB());
	}

	/**
	 * Convert the packed color {@code argb} to a WebGL Material object, see
	 * {@link #Color2Material(org.evoludo.util.Color)}.
	 *
	 * @param argb the color packed as {@code 0xAARRGGBB}
	 * @return the Material object for non-shiny surfaces with the color
	 *         {@code argb} and transparency (if applicable)
	 */
	public static MeshLambertMaterial ARGB2Material(int argb) {
		final double scale = 0.00390625; // 1/256
		return Color2Material(((argb >> 16) & 0xff) * scale, ((argb >> 8) & 0xff) * scale, (argb & 0xff) * scale,
				(argb >>> 24) * scale);
	}
}
