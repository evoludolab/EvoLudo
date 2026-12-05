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

package org.evoludo.simulator.modules;

import java.util.Arrays;
import java.util.Objects;

import org.evoludo.math.ArrayMath;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.models.IBSDPopulation;
import org.evoludo.simulator.models.IBSGroup;
import org.evoludo.simulator.models.Model;
import org.evoludo.simulator.models.Model.HasIBS;
import org.evoludo.simulator.modules.Features.Payoffs;
import org.evoludo.simulator.views.HasHistogram;
import org.evoludo.simulator.views.HasMean;
import org.evoludo.simulator.views.HasPop2D;
import org.evoludo.simulator.views.HasPop3D;
import org.evoludo.util.CLOCategory;
import org.evoludo.util.CLODelegate;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOption;
import org.evoludo.util.Color;
import org.evoludo.util.Formatter;
import org.evoludo.util.Plist;

/**
 * Cooperation in dynamical networks.
 * 
 * @author Christoph Hauert
 */
public class NetGames extends Discrete implements Payoffs,
		HasIBS,
		HasPop2D.Traits, HasPop3D.Traits, HasMean.Traits, HasPop2D.Fitness,
		HasPop3D.Fitness, HasMean.Fitness, HasHistogram.Fitness, HasHistogram.Degree,
		HasHistogram.StatisticsStationary {

	/**
	 * The cost-to-benefit ratio of cooperation.
	 */
	double ratio = 1.0;

	/**
	 * The selection strength on differences in payoff or cooperativity.
	 */
	double selection = 1.0;

	/**
	 * The probability to pick a random model for comparison.
	 */
	double pRandomSample = 0.01;

	// // individual versus social learning
	// public final static int POPULATION_UPDATE_INDIVIDUAL = '-';
	// public final static int POPULATION_UPDATE_SOCIAL = '+';

	/**
	 * The color index of altruists.
	 */
	public static final int TYPE_ALTRUIST = 2;

	/**
	 * The color index of fair players.
	 */
	public static final int TYPE_FAIR = 1;

	/**
	 * The color index of egoists.
	 */
	public static final int TYPE_EGOIST = 0;

	/**
	 * The colors for altruists, fair players, and egoists.
	 */
	Color[] typeColor;

	/**
	 * Create a new instance of the module for cooperation in dynamical networks,
	 * where the network structure encodes the individuals behaviour.
	 * 
	 * @param engine the manager of modules and pacemaker for running the model
	 */
	public NetGames(EvoLudo engine) {
		super(engine);
		nTraits = 2; // cooperativity and activity
	}

	@Override
	public void load() {
		super.load();
		// trait names (optional)
		setTraitNames(new String[] { "Cooperativity", "Activity" });
		// type colors; different from trait colors because we have three types
		// (egoists, fair, altruists) but only two traits (cooperativity, activity)
		typeColor = new Color[] { Color.RED, Color.YELLOW, Color.GREEN };
	}

	@Override
	public void unload() {
		super.unload();
		typeColor = null;
	}

	@Override
	public String getKey() {
		return "NG";
	}

	@Override
	public String getAuthors() {
		return "Christoph Hauert & Lucas Wardil";
	}

	@Override
	public String getTitle() {
		return "Network Games";
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Dynamical networks use a custom mapping for colors.
	 */
	@Override
	public <T> ColorMap<T> processColorMap(ColorMap<T> colorMap) {
		// Hack alert: originally this is an ColorMap.Index but we want a gradient
		if (colorMap instanceof ColorMap.Index) {
			ColorMap.Gradient1D<T> cMap1D = ((ColorMap.Index<T>) colorMap).toGradient1D(500);
			cMap1D.setGradient(
					new Color[] { typeColor[0].withAlpha(Color.TRANSLUCENT), //
							typeColor[1].withAlpha(Color.TRANSLUCENT), //
							typeColor[2].withAlpha(Color.TRANSLUCENT) });
			cMap1D.setRange(-1.0, 1.0);
			return cMap1D;
		}
		return colorMap;
	}

	@Override
	public double getMinPayoff() {
		return getIBSPopulation().getMinScore();
	}

	@Override
	public double getMaxPayoff() {
		return getIBSPopulation().getMaxScore();
	}

	// @Override
	// public boolean getMeanTraits(double[] mean) {
	// interaction.evaluate();
	// mean[0] = interaction.avgTot; // avg. activity
	// mean[1] = interaction.avgOut; // avg. cooperativity
	// return true;
	// }

	// @Override
	// public boolean getMeanFitness(double[] meanscores) {
	// double[] performance = pop.performance;
	// meanscores[0] = performance[1]; // min
	// meanscores[1] = performance[2]; // max
	// meanscores[2] = performance[0]; // mean
	// return true;
	// }

	/**
	 * Set the cost-to-benefit ratio of cooperation.
	 * 
	 * @param ratio the new cost-to-benefit ratio
	 */
	public void setRatio(double ratio) {
		// costs could exceed benefits but then the getMax/MinGameScore methods need to
		// be adjusted
		ratio = Math.max(0.0, Math.min(1.0, ratio));
		if (ratio > 0.0 && ratio < Model.EPS) {
			// a ratio this small is indistinguishable from zero anywhere it gets
			// compared with Model.EPS slack (e.g. loner-node detection below); round
			// down rather than let a genuine, if tiny, connection masquerade as none
			engine.logWarning("ratio " + ratio + " too small - using 0");
			ratio = 0.0;
		}
		this.ratio = ratio;
	}

	/**
	 * Get the cost-to-benefit ratio of cooperation.
	 * 
	 * @return the cost-to-benefit ratio
	 */
	public double getRatio() {
		return ratio;
	}

	/**
	 * Set the selection strength on differences in payoffs and cooperativity.
	 * 
	 * @param selection the new selection strength
	 */
	public void setSelection(double selection) {
		this.selection = Math.max(0.0, selection);
	}

	/**
	 * Get the selection strength on differences in payoffs and cooperativity.
	 * 
	 * @return the selection strength
	 */
	public double getSelection() {
		return selection;
	}

	/**
	 * Set the probability of picking a random model for comparison.
	 * 
	 * @param prob the new probability to pick a random model
	 */
	public void setRandomSampleProb(double prob) {
		pRandomSample = prob;
	}

	/**
	 * Get the probability of picking a random model for comparison.
	 *
	 * @return the probability to pick a random model
	 */
	public double getRandomSampleProb() {
		return pRandomSample;
	}

	/**
	 * Set the color of pure altruists (only help others, don't receive any help
	 * from others).
	 * 
	 * @param altruist the new color of altruists
	 */
	public void setAltruistColor(Color altruist) {
		if (Objects.equals(typeColor[TYPE_ALTRUIST], altruist))
			return;
		typeColor[TYPE_ALTRUIST] = altruist;
		engine.fireSettingsChanged();
	}

	/**
	 * Get the color of pure altruists (only help others, don't receive any help
	 * from others).
	 * 
	 * @return the color of altruists
	 */
	public Color getAltruistColor() {
		return typeColor[TYPE_ALTRUIST];
	}

	/**
	 * Set the color of fair individuals (help the same number of individuals as
	 * help them, regardless of any potential reciprocity).
	 * 
	 * @param fair the new color of fair individuals
	 */
	public void setFairColor(Color fair) {
		if (Objects.equals(typeColor[TYPE_FAIR], fair))
			return;
		typeColor[TYPE_FAIR] = fair;
		engine.fireSettingsChanged();
	}

	/**
	 * Get the color of fair individuals (help the same number of individuals as
	 * help them, regardless of any potential reciprocity).
	 *
	 * @return the color of fair individuals
	 */
	public Color getFairColor() {
		return typeColor[TYPE_FAIR];
	}

	/**
	 * Set the color of pure egoists (only receive help from others, don't provide
	 * any help to others).
	 *
	 * @param egoist the new color of egoists
	 */
	public void setEgoistColor(Color egoist) {
		if (Objects.equals(typeColor[TYPE_EGOIST], egoist))
			return;
		typeColor[TYPE_EGOIST] = egoist;
		engine.fireSettingsChanged();
	}

	/**
	 * Get the color of pure egoists (only receive help from others, don't provide
	 * any help to others).
	 *
	 * @return the color of egoists
	 */
	public Color getEgoistColor() {
		return typeColor[TYPE_EGOIST];
	}

	/**
	 * Command line option to set the cost-to-benefit ratio of cooperation.
	 */
	public final CLOption cloRatio = new CLOption("ratio", "1", CLOCategory.Module,
			"--ratio <r>     cost-to-benefit ratio of cooperative act", new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse the cost-to-benefit ratio of cooperation.
				 * 
				 * @param arg the cost-to-benefit ratio of cooperation
				 */
				@Override
				public boolean parse(String arg) {
					setRatio(CLOParser.parseDouble(arg));
					return true;
				}
			});

	/**
	 * Command line option to set the cost-to-benefit ratio of cooperation.
	 */
	public final CLOption cloSelection = new CLOption("selection", "1", CLOCategory.Module,
			"--selection <s>  selection strength", new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse the cost-to-benefit ratio of cooperation.
				 * 
				 * @param arg the cost-to-benefit ratio of cooperation
				 */
				@Override
				public boolean parse(String arg) {
					setSelection(CLOParser.parseDouble(arg));
					return true;
				}
			});

	/**
	 * Command line option to set the colors for altruists, fair players, and
	 * egoists.
	 */
	public final CLOption cloColors = new CLOption("colors", "green;yellow;red", CLOCategory.GUI,
			"--colors <a[;f[;e]]>  colors for altruists, fair and egoists\n"
					+ "                <a:f:e>: color name or '(r,g,b[,a])' tuplet (r,g,b,a in 0-255)",
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse the (array of) color(s) for altruists, fair players, and egoists. Up to
				 * three colors can be specified in the aforementioned sequence separated by
				 * {@value CLOParser.MATRIX_DELIMITER}. The colors can be specified by their
				 * names, as greyscale, RGB triplets or RGBA quadruplets.
				 * 
				 * @param arg the (array of) color(s)
				 * 
				 * @see CLOParser#parseColor(String)
				 */
				@Override
				public boolean parse(String arg) {
					String[] colorNames = arg.split(CLOParser.MATRIX_DELIMITER);
					switch (colorNames.length) {
						case 3:
							setEgoistColor(CLOParser.parseColor(colorNames[2]));
							//$FALL-THROUGH$
						case 2:
							setFairColor(CLOParser.parseColor(colorNames[1]));
							//$FALL-THROUGH$
						case 1:
							setAltruistColor(CLOParser.parseColor(colorNames[0]));
							return true;
						case 0:
							return false;
						default: // more than three colors - ignore but first three
							engine.logWarning("too many colors - ignored");
							return false;
					}
				}
			});

	@Override
	public void collectCLO(CLOParser parser) {
		super.collectCLO(parser);
		// make room for our own color option
		parser.removeCLO(cloTraitColors.getName());
		// prepare command line options
		parser.addCLO(cloRatio);
		parser.addCLO(cloSelection);
		// add our version of the --colors option
		parser.addCLO(cloColors);
	}

	@Override
	public void adjustCLO(CLOParser parser) {
		parser.removeCLO(new String[] { "popupdate", "playerupdate", "geometry", "geominter", "geomcomp",
				"mutation", "fitnessmap" });

		cloGeometry.clearKeys();
		cloGeometry.addKey(GeometryType.DYNAMIC);
		cloGeometry.setDefault(GeometryType.DYNAMIC.getKey());
		// parse default (and only option) for geometry
		cloGeometry.parse();

		// only graph dynamics allowed
		CLOption popt = getIBSPopulation().getPopulationUpdate().clo;
		popt.clearKeys();
		popt.addKey("individual", "individual learning - link to random members");
	}

	@Override
	public NetGames.IBSPop createIBSPopulation() {
		return new NetGames.IBSPop(engine, this);
	}

	/**
	 * The extension for IBS simulations implement cooperative actions on dynamical
	 * networks.
	 */
	public class IBSPop extends IBSDPopulation {

		/**
		 * The array with the mean, minimum, and maximum fitness of individuals.
		 */
		double[] performance;

		/**
		 * Create a new instance of the IBS model for cooperative actions on dynamical
		 * networks.
		 * 
		 * @param engine the pacemaker for running the model
		 * @param module the module that defines the game
		 */
		protected IBSPop(EvoLudo engine, NetGames module) {
			super(engine, module);
		}

		@Override
		public synchronized void reset() {
			super.reset();
			// free memory that is not needed (strategies not needed as well...)
			fitness = null;
			interactions = null;
			traitsNext = null;
			tags = null;
		}

		@Override
		public void init() {
			// do not call super
			if (performance == null || performance.length != 3)
				performance = new double[3];
			updateFitnessMean();
		}

		@Override
		public String getStatus() {
			return "Scores - mean: " + Formatter.formatFix(performance[0], 3)
					+ ", min: " + Formatter.formatFix(performance[1], 3)
					+ ", max: " + Formatter.formatFix(performance[2], 3);
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Node states in network games are encoded in the current link structure
		 * rather than in discrete trait arrays, so the generic node-editing shortcut
		 * is disabled for this population.
		 */
		@Override
		public boolean mouseHitNode(int hit, boolean alt) {
			return false;
		}

		@Override
		protected void checkLimitedTesting() {
			// suppress warning about directed links - ok here.
		}

		@Override
		public int step() {
			int focal = random0n(nPopulation);
			// switch( populationUpdateType ) {
			// // individual learning - preferentially link to prosperous members of
			// population
			// case POPULATION_UPDATE_INDIVIDUAL:
			updatePlayerIndividual(focal);
			// // social learning - preferentially link to prosperous friends of friends
			// case POPULATION_UPDATE_SOCIAL:
			// }
			updateFitnessMean();
			return 1;
		}

		/**
		 * Update the focal individual with index {@code focal} by probabilistically
		 * <ol>
		 * <li>removing links from more successful <em>and</em> less cooperative
		 * individuals,
		 * <li>adding links to more successful <em>and</em> more cooperative
		 * individuals. Links to existing neighbours are duplicated, which serves as
		 * a stand-in for link weights, see {@link #addCandidate(int, int)}.
		 * </ol>
		 * 
		 * @param focal the index of the individual to be updated
		 * 
		 * @see #removeCandidate(int, int)
		 * @see #addCandidate(int, int)
		 */
		protected void updatePlayerIndividual(int focal) {
			int k = interaction.out[focal].length;
			// remove links from more successful _and_ less cooperative individuals
			if (k > 0) {
				int mdl = interaction.out[focal][random0n(k)];
				if (removeCandidate(focal, mdl))
					interaction.removeLinkAt(focal, mdl);
			}
			// add links to more successful _and_ more cooperative individuals
			int mdl = random0n(nPopulation - 1);
			if (mdl >= focal)
				mdl++;
			if (addCandidate(focal, mdl))
				interaction.addLinkAt(focal, mdl);
		}

		/**
		 * The focal individual with index {@code focal} considers acts of cooperation
		 * towards the candidate member with index {@code mdl} through a probabilistic
		 * comparison of their differences in fitness as well as in levels of
		 * cooperativity. Links are more likely established to more successful
		 * <em>and</em> more cooperative individuals.
		 * 
		 * <p>
		 * <strong>Note:</strong> the candidate may already be a neighbour of the
		 * focal individual. In that case an additional, duplicate link is
		 * established. Duplicate links are intentional and serve as a stand-in for
		 * link weights: each link represents one act of cooperation such that
		 * repeated links strengthen the connection. A future extension could replace
		 * duplicate links by proper link weights that are adjusted instead, which
		 * would require weighted geometries.
		 * 
		 * @param focal the index of the focal individual
		 * @param mdl   the index of the candidate member
		 * @return {@code true} to establish the direct link from {@code focal} to
		 *         {@code mdl}
		 * 
		 * @see #getFitnessDiff(int, int)
		 * @see #getCooperativityDiff(int, int)
		 * @see #getProbability(double)
		 */
		protected boolean addCandidate(int focal, int mdl) {
			return (random01() < getProbability(getFitnessDiff(focal, mdl))
					* getProbability(getCooperativityDiff(focal, mdl)));
		}

		/**
		 * The focal individual with index {@code focal} considers to stop acts of
		 * cooperation towards the candidate member with index {@code mdl} through a
		 * probabilistic comparison of their differences in fitness as well as in levels
		 * of cooperativity. Links to more successful <em>and</em> less cooperative
		 * individuals are more likely removed.
		 *
		 * @param focal the index of the focal individual
		 * @param mdl   the index of the candidate member
		 * @return {@code true} to remove the direct link from {@code focal} to
		 *         {@code mdl}
		 */
		protected boolean removeCandidate(int focal, int mdl) {
			return (random01() < getProbability(getFitnessDiff(focal, mdl))
					* getProbability(-getCooperativityDiff(focal, mdl)));
		}

		/**
		 * Calculate the difference in fitness of individual with index {@code focal} as
		 * compared to the model individual with index {@code mdl}. The fitness
		 * difference is normalized to {@code [-1,1]} where negative differences refer
		 * to models that do worse and positive ones to models that perform better.
		 * 
		 * @param focal the index of the focal individual
		 * @param mdl   the index of the candidate member
		 * @return the normalized difference in fitness
		 */
		protected double getFitnessDiff(int focal, int mdl) {
			int kinf = interaction.in[focal].length;
			int kinm = interaction.in[mdl].length;
			int koutf = interaction.out[focal].length;
			int koutm = interaction.out[mdl].length;
			int totout = koutf + koutm;
			if (totout + kinf + kinm == 0)
				return 0.0;
			return (kinm - kinf - ratio * (koutm - koutf)) / (totout * ratio + kinm + kinf);
		}

		/**
		 * Calculate the difference in cooperativity of individual index {@code focal}
		 * as compared to the model individual with index {@code mdl}. The cooperativity
		 * difference is normalized to {@code [-1,1]} where negative differences refer
		 * to models that are less cooperative and positive ones to models that are more
		 * cooperative.
		 * 
		 * @param focal the index of the focal individual
		 * @param mdl   the index of the candidate member
		 * @return the normalized difference in cooperativity
		 */
		protected double getCooperativityDiff(int focal, int mdl) {
			int fout = interaction.out[focal].length;
			int mout = interaction.out[mdl].length;
			int tot = fout + mout;
			if (tot == 0)
				return 0.0;
			return (double) (mout - fout) / tot;
		}

		/**
		 * Converts the difference {@code z} into a probability following the Fermi
		 * function
		 * \[p = 1/(1+\exp(-w z)),\]
		 * where \(w\) denotes the selection strength.
		 * 
		 * @param z the difference to convert into a probability
		 * @return the probability
		 */
		protected double getProbability(double z) {
			return 1.0 / (2.0 + Math.expm1(-NetGames.this.getSelection() * z));
		}

		/**
		 * Update the mean, minimum, and maximum fitness of individuals.
		 */
		public void updateFitnessMean() {
			double sum = 0.0;
			for (int n = 0; n < nPopulation; n++) {
				double c = interaction.out[n].length * ratio;
				double b = interaction.in[n].length;
				if (b + c < Model.EPS) {
					// loner node
					scores[n] = 0.0;
					continue;
				}
				double score = b - c;
				scores[n] = score;
				sum += score;
			}
			performance[0] = sum / nPopulation;
			performance[1] = ArrayMath.min(scores);
			performance[2] = ArrayMath.max(scores);
			if (Math.abs(performance[1] - performance[0]) < Model.EPS) {
				performance[1] = -1.0;
				performance[2] = 1.0;
			}
		}

		@Override
		public double[] getMeanTraits(double[] mean) {
			GeometryFeatures gFeats = interaction.getFeatures();
			mean[0] = gFeats.avgTot; // avg. activity
			mean[1] = gFeats.avgOut; // avg. cooperativity
			return mean;
		}

		@Override
		public double[] getMeanFitness(double[] meanscores) {
			meanscores[0] = performance[1]; // min
			meanscores[1] = performance[2]; // max
			meanscores[2] = performance[0]; // mean
			return meanscores;
		}

		@Override
		public synchronized <T> void getFitnessData(T[] colors, ColorMap.Gradient1D<T> cMap) {
			T leafcolor = getLeafColor(colors[0], cMap);
			cMap.setRange(performance[1], performance[2]);
			for (int n = 0; n < nPopulation; n++) {
				if (interaction.out[n].length > 0 || interaction.in[n].length > 0) {
					colors[n] = cMap.translate(scores[n]);
					continue;
				}
				colors[n] = leafcolor;
			}
		}

		/**
		 * Utility method to determine the color of leaves in the network.
		 * 
		 * @param <T>  the type parameter of the color
		 * @param type the type of color to use
		 * @param cMap the color map to use
		 * @return the color of the leaf with type {@code T}
		 */
		private <T> T getLeafColor(T type, ColorMap<T> cMap) {
			T leafcolor;
			// Hack-alert: determine type of color map to use black for leaves in 2D
			// views but gray in 3D views.
			// Important: do not check for MeshLambertMaterial type because then JRE
			// will no longer compile.
			if (type == null || type instanceof String || type instanceof Color) {
				// must be color map for 2D visualizations (GWT or JRE)
				leafcolor = cMap.color2Color(Color.BLACK.withAlpha(Color.TRANSLUCENT));
			} else
				// must be color map for #D visualizations (GWT only)
				leafcolor = cMap.color2Color(Color.GRAY.withAlpha(Color.TRANSLUCENT));
			return leafcolor;
		}

		@Override
		public void getFitnessHistogramData(double[][] bins) {
			// clear bins
			Arrays.fill(bins[0], 0.0);
			Arrays.fill(bins[1], 0.0);
			int nBins = bins[0].length;
			maxScore = 1.0;
			minScore = -1.0;
			double mapPay = nBins / (maxScore - minScore);
			double mapCoop = nBins / (double) (nPopulation + nPopulation - 2);
			// fill bins
			int max = nBins - 1;
			for (int n = 0; n < nPopulation; n++) {
				double score;
				int p = interaction.out[n].length;
				double b = p * ratio;
				int q = interaction.in[n].length;
				if (b + q < Model.EPS)
					score = 0.0;
				else
					score = (q - b) / (b + q);

				int bin = (int) ((score - minScore) * mapPay);
				bin = Math.max(0, Math.min(max, bin));
				bins[0][bin]++;

				bin = (int) ((p + q) * mapCoop);
				bin = Math.max(0, Math.min(max, bin));
				bins[1][bin]++;
			}
			ArrayMath.multiply(bins[0], 1.0 / nPopulation);
			ArrayMath.multiply(bins[1], 1.0 / nPopulation);
		}

		@Override
		public double getMinScore() {
			// interaction may still be undefined
			if (interaction == null)
				return -1.0;
			GeometryFeatures gFeats = interaction.getFeatures();
			double min = gFeats.minIn - gFeats.maxOut * ratio;
			double max = gFeats.maxIn - gFeats.minOut * ratio;
			if (Math.abs(max - min) < Model.EPS)
				return -1.0;
			return min;
		}

		@Override
		public double getMaxScore() {
			// interaction may still be undefined
			if (interaction == null)
				return 1.0;
			GeometryFeatures gFeats = interaction.getFeatures();
			double min = gFeats.minIn - gFeats.maxOut * ratio;
			double max = gFeats.maxIn - gFeats.minOut * ratio;
			if (Math.abs(max - min) < Model.EPS)
				return 1.0;
			return max;
		}

		@Override
		public void resetScores() {
			// updateFitnessMean always recalcuates scores from scratch
		}

		@Override
		public void updateScores() {
			// updateFitnessMean always recalcuates scores from scratch
		}

		@Override
		public void clearTraits() {
			// traits are unused and, instead, encoded in the network structure
		}

		@Override
		public void prepareTraits() {
			// traits are unused and, instead, encoded in the network structure
		}

		@Override
		public void commitTraits() {
			// traits are unused and, instead, encoded in the network structure
		}

		@Override
		public void commitTraitAt(int index) {
			// traits are unused and, instead, encoded in the network structure
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Traits are unused and, instead, encoded in the network structure.
		 */
		@Override
		public void encodeTraits(StringBuilder plist) {
			// traits are unused and, instead, encoded in the network structure
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Traits are unused and, instead, encoded in the network structure. In
		 * particular, restoring trait counts would render the population monomorphic
		 * and stop the dynamics as converged.
		 */
		@Override
		public boolean restoreTraits(Plist plist) {
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Note:</strong> intentionally empty. Scores are fully determined by
		 * the network structure and recalculated on restore, see
		 * {@link #restoreFitness(Plist)}. Encoding them would only add a redundant
		 * array to the exported state.
		 */
		@Override
		public void encodeFitness(StringBuilder plist) {
			// scores are encoded in the network structure
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Scores are recalculated from the restored network structure, consistent
		 * with {@link #encodeFitness(StringBuilder)}, which does not encode them.
		 */
		@Override
		public boolean restoreFitness(Plist plist) {
			updateFitnessMean();
			return true;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Interactions are encoded in the network structure.
		 */
		@Override
		public void encodeInteractions(StringBuilder plist) {
			// interactions are encoded in the network structure
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * Interactions are encoded in the network structure.
		 */
		@Override
		public boolean restoreInteractions(Plist plist) {
			return true;
		}

		@Override
		public boolean haveSameTrait(int a, int b) {
			return false;
		}

		@Override
		public boolean isSameTrait(int a) {
			return false;
		}

		@Override
		protected void swapTraits(int a, int b) {
			// traits are unused and, instead, encoded in the network structure
		}

		@Override
		public void playPairGameAt(IBSGroup group) {
			// each connection represent an act of cooperation, no other games played
		}

		@Override
		public void playGroupGameAt(IBSGroup group) {
			// each connection represent an act of cooperation, no other games played
		}

		@Override
		public void playGameSyncAt(int idx) {
			// each connection represent an act of cooperation, no other games played
		}

		@Override
		public void yalpGroupGameAt(IBSGroup groupd) {
			// each connection represent an act of cooperation, no other games played
		}

		@Override
		public boolean updatePlayerBestResponse(int index, int[] group, int size) {
			return false;
		}

		@Override
		public boolean preferredPlayerBest(int me, int best, int sample) {
			return false;
		}

		@Override
		public String getTraitNameAt(int index) {
			return interaction.in[index].length + "-" + interaction.out[index].length;
		}

		@Override
		public double getFitnessAt(int idx) {
			double c = interaction.out[idx].length * ratio;
			double b = interaction.in[idx].length;
			return b - c;
		}

		@Override
		public int getInteractionsAt(int idx) {
			return -1;
		}

		@Override
		public String getTagNameAt(int idx) {
			return null;
		}

		/**
		 * {@inheritDoc}
		 * <p>
		 * <strong>Note:</strong> with the help of <code>engine</code> (see
		 * {@link org.evoludo.simulator.EvoLudoGWT} and
		 * {@link org.evoludo.simulator.EvoLudoJRE}) the color specifics of GWT and
		 * JRE are shielded from interfering with shared code. Some careful checks and
		 * casts are needed to ensure the correct color map is used while preventing
		 * re-allocation of the custom color gradients.
		 */
		@Override
		public synchronized <T> void getTraitData(T[] colors, ColorMap<T> cMap) {
			if (!(cMap instanceof ColorMap.Gradient1D))
				// this should never happen
				return;
			ColorMap.Gradient1D<T> cMap1D = (ColorMap.Gradient1D<T>) cMap;
			T leafcolor = getLeafColor(colors[0], cMap);
			// cooperativity in [-1, 1]; could adjust range for higher resolution
			// cmt.setRange(-1.0, 1.0);
			for (int n = 0; n < nPopulation; n++) {
				int kout = interaction.out[n].length;
				int kin = interaction.in[n].length;
				if (kin + kout == 0) {
					// paint nodes black that are not part of a network
					colors[n] = leafcolor;
					continue;
				}
				double cooperativity = (double) (kout - kin) / (kout + kin);
				colors[n] = cMap1D.translate(cooperativity);
			}
		}
	}
}
