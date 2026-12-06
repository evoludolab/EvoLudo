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

import java.util.Map;

import thothbot.parallax.core.client.gl2.arrays.Float32Array;
import thothbot.parallax.core.client.gl2.arrays.Uint16Array;
import thothbot.parallax.core.client.gl2.arrays.Uint8Array;
import thothbot.parallax.core.client.gl2.enums.PixelFormat;
import thothbot.parallax.core.client.gl2.enums.PixelType;
import thothbot.parallax.core.client.gl2.enums.TextureMagFilter;
import thothbot.parallax.core.client.gl2.enums.TextureMinFilter;
import thothbot.parallax.core.client.gl2.enums.TextureWrapMode;
import thothbot.parallax.core.client.shaders.Attribute;
import thothbot.parallax.core.client.shaders.Shader;
import thothbot.parallax.core.client.shaders.Uniform;
import thothbot.parallax.core.client.textures.DataTexture;
import thothbot.parallax.core.shared.cameras.Camera;
import thothbot.parallax.core.shared.core.BufferAttribute;
import thothbot.parallax.core.shared.core.BufferGeometry;
import thothbot.parallax.core.shared.core.Object3D;
import thothbot.parallax.core.shared.materials.MeshLambertMaterial;
import thothbot.parallax.core.shared.materials.ShaderMaterial;
import thothbot.parallax.core.shared.math.Color;
import thothbot.parallax.core.shared.math.Vector3;
import thothbot.parallax.core.shared.objects.Mesh;

/**
 * The nodes of a 3D graph, drawn in a few draw calls. All nodes share the same
 * shape (box or sphere) and are merged into a single, static geometry. Their
 * colors are stored in a small texture with one texel per node, such that
 * updating the colors only uploads four bytes per node, see
 * {@link #setColors(MeshLambertMaterial[])}. This replaces one mesh per node,
 * which requires one draw call, including the setup of its material, per node
 * and dominates rendering of thousands of nodes.
 * <p>
 * The nodes are shaded like {@link MeshLambertMaterial}s with an ambient color
 * of {@code 0.7} times the color of the node, see
 * {@link org.evoludo.simulator.ColorMap3D#Color2Material(double, double, double, double)},
 * lit by an ambient light {@code 0x666666} and a white point light attached to
 * the camera, see {@link #LIGHT_POSITION}.
 * <p>
 * Opaque and translucent nodes are drawn in two passes: first the opaque nodes
 * and then, blended on top, the translucent ones. For blending, translucent
 * nodes must be drawn from back to front. Hence, if there are translucent
 * nodes, the nodes are sorted by their distance to the camera whenever the
 * camera or the nodes moved, see {@link #prepare(Camera)}, and the geometry is
 * rearranged accordingly: node {@code order[s]} occupies slot {@code s} of the
 * geometry.
 * <p>
 * Picking is done analytically, see {@link #findNode(Vector3, Vector3)}.
 *
 * @author Christoph Hauert
 */
public class Nodes3D extends Object3D {

	/**
	 * The shapes of nodes.
	 */
	public enum Shape {

		/**
		 * Nodes are cubes.
		 */
		BOX,

		/**
		 * Nodes are spheres.
		 */
		SPHERE
	}

	/**
	 * The number of segments around the equator of spheres.
	 */
	private static final int SPHERE_SEGMENTS = 16;

	/**
	 * The number of segments from pole to pole of spheres.
	 */
	private static final int SPHERE_RINGS = 12;

	/**
	 * The maximum number of vertices addressable by one draw call with 16-bit
	 * indices.
	 */
	private static final int MAX_VERTICES_PER_CALL = 65536;

	/**
	 * The width of the color texture in texels. Must be a power of two.
	 */
	private static final int TEXTURE_WIDTH = 256;

	/**
	 * The position of the point light in the coordinates of the camera. The light
	 * is attached to the camera, see {@code PopGraph3D.Pop3DScene#setOrtho}.
	 */
	private static final Vector3 LIGHT_POSITION = new Vector3(-1000, 1000, 1000);

	/**
	 * The strength of the specular highlight of spheres, such that dark spheres
	 * do not look like flat disks. Boxes have no highlight: on their flat faces
	 * it shows as a sheen across the whole lattice, which lightens the colors of
	 * nodes, e.g. turns black into gray.
	 */
	private static final double SPECULAR = 0.35;

	/**
	 * The shininess of the nodes, i.e. the exponent of the specular highlight.
	 * Larger values give smaller, sharper highlights.
	 */
	private static final String SHININESS = "30.0";

	/**
	 * The shape of the nodes.
	 */
	private Shape shape;

	/**
	 * The size of the nodes: the edge length of boxes or the radius of spheres.
	 */
	private double size;

	/**
	 * The number of nodes.
	 */
	private int count;

	/**
	 * The positions of the vertices of a single node, relative to its center.
	 */
	private double[] unitPositions;

	/**
	 * The normals of the vertices of a single node.
	 */
	private double[] unitNormals;

	/**
	 * The indices of the vertices of the triangles of a single node.
	 */
	private int[] unitIndices;

	/**
	 * The {@code x}-coordinates of the centers of the nodes.
	 */
	private double[] centerX = new double[0];

	/**
	 * The {@code y}-coordinates of the centers of the nodes.
	 */
	private double[] centerY = new double[0];

	/**
	 * The {@code z}-coordinates of the centers of the nodes.
	 */
	private double[] centerZ = new double[0];

	/**
	 * The scaling of the nodes.
	 */
	private double[] scale = new double[0];

	/**
	 * The positions of the vertices of all nodes, ordered by node.
	 */
	private Float32Array nodePositions;

	/**
	 * The positions of the vertices of all nodes, ordered by slot, see
	 * {@link #order}.
	 */
	private BufferAttribute positions;

	/**
	 * The indices of the nodes of all vertices, ordered by slot, see
	 * {@link #order}. The shader uses them to look up the colors of nodes.
	 */
	private BufferAttribute nodeIndices;

	/**
	 * The order in which the nodes are drawn: slot {@code s} of the geometry holds
	 * node {@code order[s]}.
	 */
	private int[] order = new int[0];

	/**
	 * The flag to indicate that nodes moved and the positions in the geometry
	 * need to be updated.
	 */
	private boolean moved;

	/**
	 * The flag to indicate that some nodes are opaque.
	 */
	private boolean hasOpaque = true;

	/**
	 * The flag to indicate that some nodes are translucent and hence need to be
	 * drawn from back to front.
	 */
	private boolean hasTranslucent;

	/**
	 * The colors of the nodes as RGBA, one texel per node.
	 */
	private final DataTexture colors;

	/**
	 * The shader material for the opaque nodes.
	 */
	private NodeMaterial opaqueMaterial;

	/**
	 * The shader material for the translucent nodes.
	 */
	private NodeMaterial translucentMaterial;

	/**
	 * The flag to indicate that the WebGL context was released and all resources
	 * on the GPU (shader programs, buffers and textures) need to be recreated
	 * before rendering the next frame, see {@link #release()}.
	 */
	private boolean released;

	/**
	 * The mesh drawing the opaque nodes.
	 */
	private Mesh opaque;

	/**
	 * The mesh drawing the translucent nodes.
	 */
	private Mesh translucent;

	/**
	 * Create the (empty) nodes of a 3D graph.
	 */
	public Nodes3D() {
		colors = new DataTexture(TEXTURE_WIDTH, 1);
		colors.setFormat(PixelFormat.RGBA);
		colors.setType(PixelType.UNSIGNED_BYTE);
		colors.setMagFilter(TextureMagFilter.NEAREST);
		colors.setMinFilter(TextureMinFilter.NEAREST);
		colors.setWrapS(TextureWrapMode.CLAMP_TO_EDGE);
		colors.setWrapT(TextureWrapMode.CLAMP_TO_EDGE);
		colors.setGenerateMipmaps(false);
		colors.setFlipY(false);
		colors.setData(Uint8Array.create(TEXTURE_WIDTH * 4));
		opaqueMaterial = new NodeMaterial(false);
		translucentMaterial = new NodeMaterial(true);
	}

	/**
	 * Allocate {@code nodes} nodes of shape {@code shape} with size
	 * {@code size}, i.e. the edge length of boxes or the radius of spheres. The
	 * nodes still need to be placed, see
	 * {@link #setNode(int, double, double, double, double)}, and colored, see
	 * {@link #setColors(MeshLambertMaterial[])}.
	 *
	 * @param nodes     the number of nodes
	 * @param nodeShape the shape of nodes
	 * @param nodeSize  the size of nodes
	 */
	public void allocate(int nodes, Shape nodeShape, double nodeSize) {
		count = nodes;
		if (shape != nodeShape || size != nodeSize) {
			shape = nodeShape;
			size = nodeSize;
			if (shape == Shape.BOX)
				createBox(0.5 * size);
			else
				createSphere(size);
		}
		if (centerX.length != count) {
			centerX = new double[count];
			centerY = new double[count];
			centerZ = new double[count];
			scale = new double[count];
			order = new int[count];
		}
		createGeometry();
		resizeTexture();
	}

	/**
	 * Get the number of nodes.
	 *
	 * @return the number of nodes
	 */
	public int getCount() {
		return count;
	}

	/**
	 * Create the vertices, normals and triangles of a cube with half the edge
	 * length {@code half}. Each face has its own four vertices to get sharp
	 * edges.
	 *
	 * @param half half the edge length
	 */
	private void createBox(double half) {
		// normal, followed by two tangents u, v with u x v = normal
		double[][] faces = {
				{ 1, 0, 0, 0, 1, 0, 0, 0, 1 },
				{ -1, 0, 0, 0, 0, 1, 0, 1, 0 },
				{ 0, 1, 0, 0, 0, 1, 1, 0, 0 },
				{ 0, -1, 0, 1, 0, 0, 0, 0, 1 },
				{ 0, 0, 1, 1, 0, 0, 0, 1, 0 },
				{ 0, 0, -1, 0, 1, 0, 1, 0, 0 } };
		// corners of faces in counter-clockwise order, seen from outside
		int[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
		int[] triangles = { 0, 1, 2, 0, 2, 3 };
		unitPositions = new double[faces.length * 4 * 3];
		unitNormals = new double[unitPositions.length];
		unitIndices = new int[faces.length * 6];
		int v = 0;
		int i = 0;
		for (int f = 0; f < faces.length; f++) {
			double[] face = faces[f];
			int base = f * 4;
			for (int[] corner : corners) {
				for (int d = 0; d < 3; d++) {
					unitPositions[v + d] = half * (face[d] + corner[0] * face[3 + d] + corner[1] * face[6 + d]);
					unitNormals[v + d] = face[d];
				}
				v += 3;
			}
			for (int t : triangles)
				unitIndices[i++] = base + t;
		}
	}

	/**
	 * Create the vertices, normals and triangles of a sphere with radius
	 * {@code radius}, with {@link #SPHERE_SEGMENTS} segments around the equator
	 * and {@link #SPHERE_RINGS} segments from pole to pole.
	 *
	 * @param radius the radius of the sphere
	 */
	private void createSphere(double radius) {
		int cols = SPHERE_SEGMENTS + 1;
		int rows = SPHERE_RINGS + 1;
		unitPositions = new double[cols * rows * 3];
		unitNormals = new double[unitPositions.length];
		int v = 0;
		for (int y = 0; y < rows; y++) {
			double theta = Math.PI * y / SPHERE_RINGS;
			for (int x = 0; x < cols; x++) {
				double phi = 2.0 * Math.PI * x / SPHERE_SEGMENTS;
				double nx = -Math.cos(phi) * Math.sin(theta);
				double ny = Math.cos(theta);
				double nz = Math.sin(phi) * Math.sin(theta);
				unitNormals[v] = nx;
				unitNormals[v + 1] = ny;
				unitNormals[v + 2] = nz;
				unitPositions[v] = radius * nx;
				unitPositions[v + 1] = radius * ny;
				unitPositions[v + 2] = radius * nz;
				v += 3;
			}
		}
		unitIndices = new int[SPHERE_SEGMENTS * SPHERE_RINGS * 6];
		int i = 0;
		for (int y = 0; y < SPHERE_RINGS; y++) {
			for (int x = 0; x < SPHERE_SEGMENTS; x++) {
				// vertices a, a+1 on this ring and b, b+1 on the next
				int a = y * cols + x;
				int b = a + cols;
				unitIndices[i++] = a + 1;
				unitIndices[i++] = a;
				unitIndices[i++] = b + 1;
				unitIndices[i++] = a;
				unitIndices[i++] = b;
				unitIndices[i++] = b + 1;
			}
		}
	}

	/**
	 * Create the geometry for all nodes: the positions, normals and node indices
	 * of all vertices and the indices of all triangles. Nodes are split into
	 * chunks of at most {@link #MAX_VERTICES_PER_CALL} vertices, which are drawn
	 * in separate draw calls. The meshes are replaced, because the renderer caches
	 * the buffers of geometries.
	 */
	private void createGeometry() {
		for (int k = 0; k < count; k++)
			order[k] = k;
		moved = true;
		int nVertices = unitPositions.length / 3;
		int nIndices = unitIndices.length;
		int vertices = count * nVertices;
		nodePositions = Float32Array.create(vertices * 3);
		Float32Array position = Float32Array.create(vertices * 3);
		Float32Array normal = Float32Array.create(vertices * 3);
		Float32Array node = Float32Array.create(vertices);
		Uint16Array index = Uint16Array.create(count * nIndices);
		BufferGeometry geometry = new BufferGeometry();
		int nodesPerCall = MAX_VERTICES_PER_CALL / nVertices;
		int v = 0;
		int i = 0;
		for (int k = 0; k < count; k++) {
			int first = k % nodesPerCall;
			if (first == 0)
				geometry.addDrawCall(i, Math.min(nodesPerCall, count - k) * nIndices, k * nVertices);
			for (int n = 0; n < nVertices; n++) {
				int n3 = n * 3;
				normal.set(v * 3, unitNormals[n3]);
				normal.set(v * 3 + 1, unitNormals[n3 + 1]);
				normal.set(v * 3 + 2, unitNormals[n3 + 2]);
				node.set(v++, k);
			}
			int offset = first * nVertices;
			for (int t = 0; t < nIndices; t++)
				index.set(i++, offset + unitIndices[t]);
		}
		positions = new BufferAttribute(position, 3);
		positions.setNumItems(vertices);
		BufferAttribute normals = new BufferAttribute(normal, 3);
		normals.setNumItems(vertices);
		nodeIndices = new BufferAttribute(node, 1);
		nodeIndices.setNumItems(vertices);
		BufferAttribute indices = new BufferAttribute(index, 1);
		indices.setNumItems(count * nIndices);
		geometry.addAttribute("index", indices);
		geometry.addAttribute("position", positions);
		geometry.addAttribute("normal", normals);
		geometry.addAttribute("node", nodeIndices);
		if (opaque != null) {
			remove(opaque);
			remove(translucent);
		}
		opaque = createMesh(geometry, opaqueMaterial);
		translucent = createMesh(geometry, translucentMaterial);
		add(opaque);
		add(translucent);
		updateVisibility();
	}

	/**
	 * Show the meshes for opaque and translucent nodes only if any nodes are
	 * opaque or translucent, respectively.
	 */
	private void updateVisibility() {
		if (opaque == null)
			return;
		opaque.setVisible(hasOpaque);
		translucent.setVisible(hasTranslucent);
	}

	/**
	 * Create a mesh for drawing the nodes in {@code geometry} with material
	 * {@code material}.
	 *
	 * @param geometry the geometry of the nodes
	 * @param material the material of the nodes
	 * @return the mesh
	 */
	private static Mesh createMesh(BufferGeometry geometry, ShaderMaterial material) {
		Mesh mesh = new Mesh(geometry, material);
		// the nodes cover the entire universe; no need to check the frustum
		mesh.setFrustumCulled(false);
		mesh.setMatrixAutoUpdate(false);
		return mesh;
	}

	/**
	 * Resize the color texture to hold the colors of all nodes. The height of the
	 * texture is a power of two.
	 */
	private void resizeTexture() {
		int rows = 1;
		while (rows * TEXTURE_WIDTH < count)
			rows *= 2;
		if (colors.getHeight() == rows)
			return;
		colors.setHeight(rows);
		colors.setData(Uint8Array.create(TEXTURE_WIDTH * rows * 4));
	}

	/**
	 * Place node {@code k} at {@code (x, y, z)} and scale it by {@code factor}.
	 * Once all nodes are placed, the positions must be committed, see
	 * {@link #commit()}.
	 *
	 * @param k      the index of the node
	 * @param x      the {@code x}-coordinate of the center
	 * @param y      the {@code y}-coordinate of the center
	 * @param z      the {@code z}-coordinate of the center
	 * @param factor the scaling of the node
	 */
	public void setNode(int k, double x, double y, double z, double factor) {
		centerX[k] = x;
		centerY[k] = y;
		centerZ[k] = z;
		scale[k] = factor;
		int v = k * unitPositions.length;
		for (int n = 0; n < unitPositions.length; n += 3) {
			nodePositions.set(v++, x + factor * unitPositions[n]);
			nodePositions.set(v++, y + factor * unitPositions[n + 1]);
			nodePositions.set(v++, z + factor * unitPositions[n + 2]);
		}
	}

	/**
	 * Commit the positions of the nodes, such that they are uploaded to the GPU
	 * before rendering the next frame, see {@link #prepare(Camera)}.
	 */
	public void commit() {
		moved = true;
	}

	/**
	 * Prepare the nodes for rendering the scene with the camera {@code camera}.
	 * If there are translucent nodes, they are sorted from back to front. If the
	 * order changed or the nodes moved, the geometry is updated. Must be called
	 * before rendering each frame.
	 *
	 * @param camera the camera
	 */
	public void prepare(Camera camera) {
		if (count == 0 || positions == null)
			return;
		if (released)
			restore();
		// the colors must be uploaded at least once for each context
		if (colors.getWebGlTexture() == null)
			colors.setNeedsUpdate(true);
		boolean reorder = false;
		if (hasTranslucent && camera != null) {
			camera.updateMatrixWorld(false);
			Float32Array m = camera.getMatrixWorld().getArray();
			// the camera looks along its negative z-axis
			reorder = sortByDepth(order, centerX, centerY, centerZ, count, m.get(12), m.get(13), m.get(14),
					-m.get(8), -m.get(9), -m.get(10));
		}
		if (!reorder && !moved)
			return;
		arrange((Float32Array) positions.getArray(), nodePositions, (Float32Array) nodeIndices.getArray(), order,
				count, unitPositions.length / 3);
		positions.setNeedsUpdate(true);
		nodeIndices.setNeedsUpdate(true);
		moved = false;
	}

	/**
	 * Release the resources of the nodes on the GPU, e.g. because the WebGL
	 * context of the renderer is about to be lost. The resources are recreated
	 * for the new context of the renderer before rendering the next frame, see
	 * {@link #prepare(Camera)}.
	 */
	public void release() {
		released = true;
	}

	/**
	 * Recreate the resources of the nodes on the GPU for a new WebGL context: the
	 * materials (and hence the shader programs), the geometry (and hence the
	 * buffers) and the color texture. Shaders and buffers of the previous
	 * context are invalid in the new one.
	 */
	private void restore() {
		released = false;
		opaqueMaterial = new NodeMaterial(false);
		translucentMaterial = new NodeMaterial(true);
		colors.setWebGlTexture(null);
		colors.setNeedsUpdate(true);
		createGeometry();
	}

	/**
	 * Set the colors of the nodes to the colors of the materials {@code data}.
	 * Nodes without a material are invisible. The meshes for opaque and
	 * translucent nodes are shown or hidden depending on whether any nodes are
	 * opaque or translucent, respectively.
	 *
	 * @param data the materials of the nodes
	 */
	public void setColors(MeshLambertMaterial[] data) {
		Uint8Array texels = colors.getData();
		hasOpaque = false;
		hasTranslucent = false;
		int i = 0;
		int nodes = Math.min(count, data.length);
		for (int k = 0; k < nodes; k++) {
			MeshLambertMaterial material = data[k];
			if (material == null) {
				// colors not (yet) available, e.g. right after activation: invisible
				for (int c = 0; c < 4; c++)
					texels.set(i++, 0);
				continue;
			}
			Color color = material.getColor();
			int alpha = material.isTransparent() ? (int) (material.getOpacity() * 255.0 + 0.5) : 255;
			texels.set(i++, (int) (color.getR() * 255.0 + 0.5));
			texels.set(i++, (int) (color.getG() * 255.0 + 0.5));
			texels.set(i++, (int) (color.getB() * 255.0 + 0.5));
			texels.set(i++, alpha);
			hasOpaque |= (alpha == 255);
			hasTranslucent |= (alpha > 0 && alpha < 255);
		}
		colors.setNeedsUpdate(true);
		updateVisibility();
	}

	/**
	 * Find the node hit first by the ray from {@code origin} in direction
	 * {@code direction}.
	 *
	 * @param origin    the origin of the ray
	 * @param direction the (normalized) direction of the ray
	 * @return the index of the node or {@code -1} if no node is hit
	 */
	public int findNode(Vector3 origin, Vector3 direction) {
		double ox = origin.getX();
		double oy = origin.getY();
		double oz = origin.getZ();
		double dx = direction.getX();
		double dy = direction.getY();
		double dz = direction.getZ();
		double extent = (shape == Shape.BOX ? 0.5 * size : size);
		int hit = -1;
		double nearest = Double.POSITIVE_INFINITY;
		for (int k = 0; k < count; k++) {
			double r = extent * scale[k];
			double t = (shape == Shape.BOX
					? hitBox(centerX[k] - ox, centerY[k] - oy, centerZ[k] - oz, dx, dy, dz, r)
					: hitSphere(centerX[k] - ox, centerY[k] - oy, centerZ[k] - oz, dx, dy, dz, r));
			if (t < nearest) {
				nearest = t;
				hit = k;
			}
		}
		return hit;
	}

	/**
	 * Intersect the ray from the origin in direction {@code (dx, dy, dz)} with the
	 * sphere at {@code (cx, cy, cz)} with radius {@code r}.
	 *
	 * @param cx the {@code x}-coordinate of the center relative to the origin
	 * @param cy the {@code y}-coordinate of the center relative to the origin
	 * @param cz the {@code z}-coordinate of the center relative to the origin
	 * @param dx the {@code x}-component of the (normalized) direction
	 * @param dy the {@code y}-component of the (normalized) direction
	 * @param dz the {@code z}-component of the (normalized) direction
	 * @param r  the radius
	 * @return the distance to the intersection or
	 *         {@code Double.POSITIVE_INFINITY} if the sphere is missed
	 */
	private static double hitSphere(double cx, double cy, double cz, double dx, double dy, double dz, double r) {
		double along = cx * dx + cy * dy + cz * dz;
		double dist2 = cx * cx + cy * cy + cz * cz - along * along;
		double r2 = r * r;
		if (dist2 > r2)
			return Double.POSITIVE_INFINITY;
		double half = Math.sqrt(r2 - dist2);
		double t = along - half;
		if (t < 0.0)
			t = along + half;
		return t < 0.0 ? Double.POSITIVE_INFINITY : t;
	}

	/**
	 * Intersect the ray from the origin in direction {@code (dx, dy, dz)} with the
	 * axis-aligned cube at {@code (cx, cy, cz)} with half the edge length
	 * {@code half}.
	 *
	 * @param cx   the {@code x}-coordinate of the center relative to the origin
	 * @param cy   the {@code y}-coordinate of the center relative to the origin
	 * @param cz   the {@code z}-coordinate of the center relative to the origin
	 * @param dx   the {@code x}-component of the direction
	 * @param dy   the {@code y}-component of the direction
	 * @param dz   the {@code z}-component of the direction
	 * @param half half the edge length
	 * @return the distance to the intersection or
	 *         {@code Double.POSITIVE_INFINITY} if the cube is missed
	 */
	private static double hitBox(double cx, double cy, double cz, double dx, double dy, double dz, double half) {
		double[] range = { 0.0, Double.POSITIVE_INFINITY };
		if (!clip(cx, dx, half, range) || !clip(cy, dy, half, range) || !clip(cz, dz, half, range))
			return Double.POSITIVE_INFINITY;
		return range[0];
	}

	/**
	 * Clip the range of distances {@code range} along a ray to the slab of width
	 * {@code 2 half} centered at {@code c} along one axis.
	 *
	 * @param c     the center of the slab relative to the origin of the ray
	 * @param d     the component of the direction of the ray along the axis
	 * @param half  half the width of the slab
	 * @param range the range of distances, {@code [tmin, tmax]}, updated in place
	 * @return {@code true} if the range is not empty
	 */
	private static boolean clip(double c, double d, double half, double[] range) {
		if (d == 0.0)
			return Math.abs(c) <= half;
		double t1 = (c - half) / d;
		double t2 = (c + half) / d;
		range[0] = Math.max(range[0], Math.min(t1, t2));
		range[1] = Math.min(range[1], Math.max(t1, t2));
		return range[0] <= range[1];
	}

	/**
	 * Sort the nodes {@code order} by their distance to the camera at
	 * {@code (px, py, pz)} along its viewing direction {@code (fx, fy, fz)}, from
	 * the farthest to the nearest. The previous order serves as the starting
	 * point, which is mostly sorted already.
	 *
	 * @param order the order of the nodes, updated in place
	 * @param cx    the {@code x}-coordinates of the centers of the nodes
	 * @param cy    the {@code y}-coordinates of the centers of the nodes
	 * @param cz    the {@code z}-coordinates of the centers of the nodes
	 * @param count the number of nodes
	 * @param px    the {@code x}-coordinate of the camera
	 * @param py    the {@code y}-coordinate of the camera
	 * @param pz    the {@code z}-coordinate of the camera
	 * @param fx    the {@code x}-component of the viewing direction
	 * @param fy    the {@code y}-component of the viewing direction
	 * @param fz    the {@code z}-component of the viewing direction
	 * @return {@code true} if the order changed
	 */
	private static native boolean sortByDepth(int[] order, double[] cx, double[] cy, double[] cz, int count,
			double px, double py, double pz, double fx, double fy, double fz)
	/*-{
		var depth = new Float64Array(count);
		for (var k = 0; k < count; k++)
			depth[k] = (cx[k] - px) * fx + (cy[k] - py) * fy + (cz[k] - pz) * fz;
		var sorted = order.slice(0, count);
		sorted.sort(function(a, b) {
			return depth[b] - depth[a];
		});
		var changed = false;
		for (var s = 0; s < count; s++) {
			if (order[s] !== sorted[s]) {
				order[s] = sorted[s];
				changed = true;
			}
		}
		return changed;
	}-*/;

	/**
	 * Arrange the vertices of the nodes in the geometry in the order
	 * {@code order}: the positions of node {@code order[s]} are copied from
	 * {@code src} to slot {@code s} of {@code dst} and the vertices of the slot
	 * are labelled with the index of the node in {@code nodes}.
	 *
	 * @param dst      the positions of the vertices, ordered by slot
	 * @param src      the positions of the vertices, ordered by node
	 * @param nodes    the indices of the nodes of the vertices, ordered by slot
	 * @param order    the order of the nodes
	 * @param count    the number of nodes
	 * @param vertices the number of vertices per node
	 */
	private static native void arrange(Float32Array dst, Float32Array src, Float32Array nodes, int[] order,
			int count, int vertices)
	/*-{
		var len = vertices * 3;
		for (var s = 0; s < count; s++) {
			var k = order[s];
			dst.set(src.subarray(k * len, (k + 1) * len), s * len);
			nodes.fill(k, s * vertices, (s + 1) * vertices);
		}
	}-*/;

	/**
	 * Material for drawing either the opaque or the translucent nodes.
	 * <p>
	 * <strong>Note:</strong> the renderer shares shaders, including their
	 * uniforms, among all materials with the same shader source. Hence, the
	 * uniforms are set whenever the material is about to be used, see
	 * {@link #refreshUniforms(Camera, boolean)}.
	 */
	private class NodeMaterial extends ShaderMaterial {

		/**
		 * The flag to indicate whether this material draws the translucent nodes.
		 */
		private final boolean isTranslucent;

		/**
		 * Create the material for drawing the opaque or translucent nodes.
		 *
		 * @param isTranslucent {@code true} for the translucent nodes
		 */
		NodeMaterial(boolean isTranslucent) {
			super(new NodeShader());
			this.isTranslucent = isTranslucent;
			setTransparent(isTranslucent);
			setDepthWrite(true);
		}

		@Override
		public void refreshUniforms(Camera camera, boolean isGammaInput) {
			super.refreshUniforms(camera, isGammaInput);
			Map<String, Uniform> uniforms = getShader().getUniforms();
			uniforms.get("colors").setValue(colors);
			uniforms.get("translucent").setValue(isTranslucent ? 1.0 : 0.0);
			uniforms.get("texHeight").setValue((double) colors.getHeight());
			uniforms.get("lightPosition").setValue(LIGHT_POSITION);
			uniforms.get("specular").setValue(shape == Shape.SPHERE ? SPECULAR : 0.0);
		}
	}

	/**
	 * Shader for nodes with per-node colors looked up in a texture and Lambert
	 * shading. The uniform {@code translucent} selects whether the opaque
	 * ({@code 0}) or the translucent ({@code 1}) nodes are drawn; the other
	 * nodes and invisible nodes are discarded.
	 */
	private static class NodeShader extends Shader {

		/**
		 * Vertex shader source. The light is computed per vertex, as for
		 * {@link MeshLambertMaterial}: the diffuse light of the point light plus the
		 * ambient light {@code 0.4} times the ambient color {@code 0.7}.
		 */
		private static final String VERTEX_SHADER = String.join("\n",
				"attribute float node;",
				"const float texWidth = " + TEXTURE_WIDTH + ".0;",
				"uniform float texHeight;",
				"uniform vec3 lightPosition;",
				"varying vec2 vUv;",
				"varying float vLight;",
				"varying vec3 vNormal;",
				"varying vec3 vLightDir;",
				"varying vec3 vViewDir;",
				"void main() {",
				"  vec4 mvPosition = modelViewMatrix * vec4(position, 1.0);",
				"  vec3 n = normalize(normalMatrix * normal);",
				"  vec3 l = normalize(lightPosition - mvPosition.xyz);",
				"  vLight = max(dot(n, l), 0.0) + 0.28;",
				"  vNormal = n;",
				"  vLightDir = l;",
				"  vViewDir = -mvPosition.xyz;",
				"  float row = floor((node + 0.5) / texWidth);",
				"  float col = node - row * texWidth;",
				"  vUv = vec2((col + 0.5) / texWidth, (row + 0.5) / texHeight);",
				"  gl_Position = projectionMatrix * mvPosition;",
				"}");

		/**
		 * Fragment shader source. A white specular highlight (Blinn-Phong) is added
		 * per fragment, such that the shape of dark nodes remains visible. The
		 * highlight is computed per fragment because per vertex it looks blotchy on
		 * the coarse spheres.
		 */
		private static final String FRAGMENT_SHADER = String.join("\n",
				"uniform sampler2D colors;",
				"uniform float translucent;",
				"uniform float specular;",
				"const float shininess = " + SHININESS + ";",
				"varying vec2 vUv;",
				"varying float vLight;",
				"varying vec3 vNormal;",
				"varying vec3 vLightDir;",
				"varying vec3 vViewDir;",
				"void main() {",
				"  vec4 color = texture2D(colors, vUv);",
				"  float isTranslucent = color.a < 0.998 ? 1.0 : 0.0;",
				"  if (color.a < 0.002 || isTranslucent != translucent)",
				"    discard;",
				"  vec3 h = normalize(normalize(vLightDir) + normalize(vViewDir));",
				"  float spec = specular * pow(max(dot(normalize(vNormal), h), 0.0), shininess);",
				"  gl_FragColor = vec4(color.rgb * vLight + spec, color.a);",
				"}");

		/**
		 * Create the shader.
		 */
		NodeShader() {
			super(VERTEX_SHADER, FRAGMENT_SHADER);
			addAttributes("node", new Attribute(Attribute.TYPE.F, null));
		}

		/**
		 * Initialize shader uniforms.
		 */
		@Override
		protected void initUniforms() {
			addUniform("colors", new Uniform(Uniform.TYPE.T));
			addUniform("translucent", new Uniform(Uniform.TYPE.F, 0.0));
			// note: avoid Uniform.TYPE.V2, parallax uploads (x, x) instead of (x, y)
			addUniform("texHeight", new Uniform(Uniform.TYPE.F, 1.0));
			addUniform("lightPosition", new Uniform(Uniform.TYPE.V3, LIGHT_POSITION));
			addUniform("specular", new Uniform(Uniform.TYPE.F, 0.0));
		}
	}
}
