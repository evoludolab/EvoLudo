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

package org.evoludo.simulator.models;

import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.geometries.AbstractGeometry;

/**
 * Interaction and reference groups in IBS models.
 * 
 * @author Christoph Hauert
 */
public class IBSGroup {

	/**
	 * The empty group, e.g. the neighbourhood of a lone individual or if no
	 * neighbours are sampled.
	 */
	private static final int[] EMPTY = new int[0];

	/**
	 * The geometry associated with this group.
	 */
	AbstractGeometry geometry;

	/**
	 * Storage for selected interaction or reference groups.
	 */
	private int[] mem;

	/**
	 * Reference to the indices of the members of the group.
	 */
	int[] group;

	/**
	 * The index of the focal individual.
	 */
	int focal;

	/**
	 * The shared random number generator to ensure reproducibility of results.
	 * 
	 * @see org.evoludo.simulator.EvoLudo#getRNG()
	 */
	protected final RNGDistribution rng;

	/**
	 * Create a new interaction or competition group. The global, shared random
	 * number generator {@code rng} must be passed here to ensure reproducibility of
	 * the simulation results.
	 * <p>
	 * <strong>Note:</strong> The default (empty) constructor does not need to be
	 * declared private in order to prevent instantiation. The compiler does not
	 * generate a default constructor if another one exists.
	 * 
	 * @param rng the random number generator for picking interaction or reference
	 *            groups
	 */
	public IBSGroup(RNGDistribution rng) {
		this.rng = rng;
	}

	/**
	 * Set the geometry associated with this group.
	 * 
	 * @param geometry the geometry associated with group
	 */
	public void setGeometry(AbstractGeometry geometry) {
		this.geometry = geometry;
	}

	/**
	 * Sentinel value for {@code nSamples} to sample all neighbours.
	 */
	public static final int SAMPLING_ALL = 0;

	/**
	 * Sentinel value for {@code nSamples} to skip sampling altogether. Used to
	 * speed up e.g. best-response updates in well-mixed populations. Not user
	 * selectable.
	 */
	public static final int SAMPLING_NONE = -1;

	/**
	 * The sample size requested: {@code SAMPLING_ALL} samples all neighbours,
	 * {@code SAMPLING_NONE} skips sampling, and {@code k>0} samples {@code k}
	 * random interactions with {@link #nMembers} random neighbours each.
	 */
	int nSamples = SAMPLING_ALL;

	/**
	 * The number of neighbours per random interaction, e.g. {@code nGroup-1} for
	 * interactions in groups of size {@code nGroup}. For a single neighbour per
	 * interaction, {@code nSamples} distinct neighbours are drawn. Otherwise, the
	 * {@code nSamples} groups are drawn independently, i.e. neighbours are
	 * distinct within but not across groups. If at most {@code nMembers}
	 * neighbours are available, all of them form a single group.
	 */
	int nMembers = 1;

	/**
	 * The effective sample size. {@code nSampled &lt; nSamples} may hold depending
	 * on the population structure.
	 */
	int nSampled = 1;

	/**
	 * Get the number of samples: {@code SAMPLING_ALL} for all neighbours,
	 * {@code SAMPLING_NONE} for no sampling, or the number of random neighbours.
	 *
	 * @return the number of samples
	 */
	public int getNSamples() {
		return nSamples;
	}

	/**
	 * Set the number of samples: {@code SAMPLING_ALL} for all neighbours,
	 * {@code SAMPLING_NONE} for no sampling, or the number of random neighbours.
	 * Other (negative) values are ignored.
	 *
	 * @param nSamples the number of samples
	 */
	public void setNSamples(int nSamples) {
		if (nSamples < SAMPLING_NONE)
			return;
		this.nSamples = nSamples;
		allocMem();
	}

	/**
	 * Set the number of neighbours per random interaction, e.g. {@code nGroup-1}
	 * for interactions in groups of size {@code nGroup}. Values less than
	 * {@code 1} are ignored.
	 *
	 * @param nMembers the number of neighbours per interaction
	 */
	public void setNMembers(int nMembers) {
		if (nMembers < 1)
			return;
		this.nMembers = nMembers;
		allocMem();
	}

	/**
	 * Ensure that the memory for picking random neighbours is sufficient.
	 */
	private void allocMem() {
		int nDraw = nSamples * nMembers;
		if (nDraw > 0 && (mem == null || mem.length < nDraw))
			mem = new int[nDraw];
	}

	/**
	 * Checks whether the sample size is {@code nSamples}, including the sentinels
	 * {@code SAMPLING_ALL} and {@code SAMPLING_NONE}.
	 *
	 * @param nSamples the number of samples to check
	 * @return {@code true} if the sample size is {@code nSamples}
	 */
	public boolean isSampling(int nSamples) {
		return (this.nSamples == nSamples);
	}

	/**
	 * Get the number of interactions with random neighbours.
	 * 
	 * @return the number of interactions
	 */
	public int getNSampled() {
		return nSampled;
	}

	/**
	 * The flag indicating whether to include the focal individual when sampling.
	 * 
	 * <h3>Notes</h3>
	 * In the original Moran process the offspring can replace the parent. Hence,
	 * for reference groups in well-mixed populations it makes sense to include
	 * the focal individual. In contrast, self-interactions may simplify some
	 * analytical considerations but in IBS never make sense.
	 */
	boolean self;

	/**
	 * Sets whether random sampling should include the focal individual or not.
	 * 
	 * @param self {@code true} if sampling includes focal
	 */
	public void setSelf(boolean self) {
		this.self = self;
	}

	/**
	 * Gets whether random sampling includes the focal individual or not.
	 * 
	 * @return {@code true} if sampling includes focal
	 */
	public boolean getSelf() {
		return self;
	}

	/**
	 * Sets the interaction/reference group to {@code group} with a size
	 * {@code size} and the focal indiviual {@code focal}.
	 * 
	 * @param focal the index of the focal individual
	 * @param group the array with the indices of the members of the group
	 * @param size  the size of the group
	 */
	public void setGroupAt(int focal, int[] group, int size) {
		this.focal = focal;
		if (group == null) {
			this.group = EMPTY;
			nSampled = 0;
			return;
		}
		this.group = group;
		nSampled = size;
	}

	/**
	 * Gets the array of indices of the interaction/reference group members.
	 * 
	 * @return the interaction/reference group
	 */
	public int[] getGroup() {
		return group;
	}

	/**
	 * Gets the index of the focal individual.
	 * 
	 * @return the index of the focal individual
	 */
	public int getFocal() {
		return focal;
	}

	/**
	 * Picks an interaction/reference group for the focal individual {@code focal}
	 * and the population structure {@code geom}. If the flag {@code out == true}
	 * then the group is sampled from the outgoing neighbours (downstream) of the
	 * {@code focal} and from the incoming neighbours (upstream) otherwise.
	 * <p>
	 * <strong>Important:</strong> For efficiency the sampled group may be a direct
	 * reference to the population structure. For example,
	 * {@code group = out[focal]} to reference all neighbours of the focal
	 * individual. As a consequence the array group is untouchable and must
	 * <em>never</em> be manipulated because this would result in permanent changes
	 * of the population structure.
	 * 
	 * @param me         the index of the focal individual
	 * @param downstream the flag indicating whether to sample the group from the
	 *                   outgoing (downstream) or incoming (upstream) neighbours
	 * @return the interaction/reference group (same as {@code group})
	 * 
	 * @see #group
	 */
	public int[] pickAt(int me, boolean downstream) {
		focal = me;
		switch (nSamples) {
			case SAMPLING_NONE: // speeds things up e.g. for best-response in well-mixed populations
				// XXX if nSampled == 0 updatePlayerAt aborts if no references found...
				// pretend...
				nSampled = 1;
				return EMPTY;

			case SAMPLING_ALL:
				group = downstream ? geometry.out[focal] : geometry.in[focal];
				nSampled = downstream ? geometry.kout[focal] : geometry.kin[focal];
				return group;

			default:
				// sample nSamples random neighbours
				switch (geometry.getType()) {
					case WELLMIXED:
						return pickRandom(geometry.getSize());

					case HIERARCHY:
						return pickRandomHierarchy(downstream);

					default:
						return pickRandomStructured(downstream);
				}
		}
	}

	/**
	 * Pick random individuals with indices {@code 0 - (size-1)}. For a single
	 * neighbour per interaction, {@code nSamples} distinct individuals are picked.
	 * Otherwise, {@code nSamples} groups of {@code nMembers} individuals are picked
	 * independently, i.e. individuals are distinct within but not across groups.
	 * If at most {@code nMembers} individuals are available, all of them form a
	 * single group. The focal individual is included if {@code self==true}.
	 * 
	 * @param size the maximum index to pick
	 * @return the picked individuals (groups are stored consecutively)
	 * 
	 * @see #nMembers
	 */
	private int[] pickRandom(int size) {
		group = mem;
		int avail = (self ? size : size - 1);
		if (nMembers == 1 || avail <= nMembers) {
			// single group: nSamples distinct individuals or all available ones
			nSampled = Math.min(nMembers == 1 ? nSamples : nMembers, avail);
			pickGroup(null, size, 0, nSampled);
			return group;
		}
		nSampled = nSamples * nMembers;
		for (int n = 0; n < nSampled; n += nMembers)
			pickGroup(null, size, n, nMembers);
		return group;
	}

	/**
	 * Pick random individuals in structured populations either from the outgoing
	 * (downstream) or incoming (upstream) neighbours. For a single neighbour per
	 * interaction, {@code nSamples} distinct neighbours are picked. Otherwise,
	 * {@code nSamples} groups of {@code nMembers} neighbours are picked
	 * independently, i.e. neighbours are distinct within but not across groups.
	 * If at most {@code nMembers} neighbours are available, all of them form a
	 * single group.
	 * 
	 * @param downstream the flag to indicating sampling from ownstream
	 * @return the picked group
	 */
	private int[] pickRandomStructured(boolean downstream) {
		int[] src = (downstream ? geometry.out[focal] : geometry.in[focal]);
		int len = (downstream ? geometry.kout[focal] : geometry.kin[focal]);
		if (nMembers > 1) {
			// independent groups; a single group if all neighbours are needed to fill it
			if (len <= nMembers) {
				nSampled = len;
				group = src;
				return group;
			}
			group = mem;
			nSampled = nSamples * nMembers;
			for (int n = 0; n < nSampled; n += nMembers)
				pickGroup(src, len, n, nMembers);
			return group;
		}
		if (len <= nSamples) {
			nSampled = len;
			group = src;
			return group;
		}
		group = mem;
		nSampled = nSamples;
		if (nSamples == 1) {
			// optimization: single reference is commonly used and saves copying of all
			// neighbors.
			group[0] = geometry.pickNeighbor(focal, downstream);
			return group;
		}
		// make sure memory is sufficient for picking
		if (group.length < len) {
			mem = new int[len];
			group = mem;
		}
		System.arraycopy(src, 0, group, 0, len);
		if (nSamples > len / 2) {
			for (int n = 0; n < len - nSamples; n++) {
				int aRand = rng.random0n(len - n);
				group[aRand] = group[len - n - 1];
			}
			return group;
		}
		for (int n = 0; n < nSamples; n++) {
			int aRand = rng.random0n(len - n) + n;
			int swap = group[n];
			group[n] = group[aRand];
			group[aRand] = swap;
		}
		return group;
	}

	/**
	 * Pick group of {@code nSamples} random individual in hierarchical structures
	 * either from the outgoing (downstream) or incoming (upstream) neighbours.
	 * 
	 * @param downstream the flag to indicating sampling from ownstream
	 * @return the picked group
	 */
	private int[] pickRandomHierarchy(boolean downstream) {
		if (nSamples * nMembers != 1) {
			throw new UnsupportedOperationException(
					"sampling of groups (≥2) in hierarchical structures not (yet) implemented!");
		}
		nSampled = 1;
		group = mem;
		group[0] = geometry.pickNeighbor(focal, downstream);
		return group;
	}

	/**
	 * Pick {@code count} distinct random individuals and store them in
	 * {@code group} starting at index {@code offset}. If {@code src==null},
	 * individuals are picked among the indices {@code 0 - (size-1)} and the focal
	 * individual is included if {@code self==true}. Otherwise, individuals are
	 * picked among the first {@code size} entries of {@code src}, e.g. the
	 * neighbours of the focal individual.
	 * 
	 * @param src    the individuals to pick from or {@code null} for all
	 * @param size   the number of individuals to pick from (including the focal
	 *               individual if {@code src==null})
	 * @param offset the index in {@code group} of the first pick
	 * @param count  the number of individuals to pick
	 */
	private void pickGroup(int[] src, int size, int offset, int count) {
		boolean exclFocal = (src == null && !self);
		int max = (exclFocal ? size - 1 : size);
		int end = offset + count;
		int n = offset;
		while (n < end) {
			int aPick = rng.random0n(max);
			if (exclFocal && aPick >= focal)
				aPick++;
			if (src != null)
				aPick = src[aPick];
			// sample without replacement
			int i = offset;
			while (i < n && group[i] != aPick)
				i++;
			if (i == n)
				group[n++] = aPick;
		}
	}
}
