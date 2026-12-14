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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;

import org.evoludo.simulator.models.Model;
import org.evoludo.util.PlistParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit tests for saving and restoring the state of models. A run that is saved,
 * restored and resumed must be indistinguishable from an uninterrupted run. The
 * reference tests never restore a state and hence cannot detect such problems.
 * <p>
 * The encoded states are compared, which includes the state of the random number
 * generator. Floating point numbers are encoded bit by bit and hence even the
 * slightest difference is detected.
 * <p>
 * Run the tests with {@code mvn -o -pl EvoLudoJRE test -Dtest=SaveResumeTest}
 * (requires an installed {@code EvoLudoCore}).
 */
class SaveResumeTest {

	/**
	 * The number of steps before saving the state as well as after restoring it.
	 */
	private static final int STEPS = 5;

	/**
	 * The maximum number of steps to wait for convergence.
	 */
	private static final int MAX_STEPS = 10000;

	/**
	 * The module and payoffs for optional public goods games, which
	 * exhibit cyclic dynamics and hence do not converge quickly.
	 */
	private static final String CDL = "--module CDL --interest 3 --groupsize 5 --loner 1 --cost 1 ";

	/**
	 * Create an engine and process the command line options {@code clo}. Only severe
	 * messages are logged.
	 *
	 * @param clo the command line options
	 * @return the engine, with the model not yet initialized
	 */
	private static EvoLudoJRE createEngine(String clo) {
		EvoLudoJRE engine = new EvoLudoJRE();
		engine.getLogger().setLevel(Level.SEVERE);
		engine.setCLO("--seed 0 " + clo + " --delay 0");
		assertEquals(0, engine.parseCLO(), "problems parsing '" + clo + "'");
		return engine;
	}

	/**
	 * Create an engine and initialize the model with the options {@code clo}.
	 *
	 * @param clo the command line options
	 * @return the engine ready to run
	 */
	private static EvoLudoJRE start(String clo) {
		EvoLudoJRE engine = createEngine(clo);
		engine.modelReset();
		return engine;
	}

	/**
	 * Create another engine with the options {@code clo} and restore {@code state}.
	 *
	 * @param clo   the command line options
	 * @param state the encoded state
	 * @return the engine ready to resume
	 */
	private static EvoLudoJRE restore(String clo, String state) {
		EvoLudoJRE engine = start(clo);
		assertTrue(engine.restoreState(PlistParser.parse(state)), "failed to restore '" + clo + "'");
		return engine;
	}

	/**
	 * Advance the model by {@code steps} reporting intervals. The model must not
	 * converge because otherwise the test would be meaningless.
	 *
	 * @param engine the engine with the model to run
	 * @param steps  the number of steps
	 */
	private static void run(EvoLudoJRE engine, int steps) {
		Model model = engine.getModel();
		for (int n = 0; n < steps; n++)
			assertTrue(model.next(model.getTimeStep()), "model stopped early at time " + model.getTime());
	}

	/**
	 * Encode the state of the model. The date of the export is removed.
	 *
	 * @param engine the engine with the model
	 * @return the encoded state
	 */
	private static String save(EvoLudoJRE engine) {
		return engine.encodeState().replaceFirst("<key>Export date</key>\\s*<string>[^<]*</string>\\s*", "");
	}

	/**
	 * Assert that two encoded states are identical. Reports the key of the first
	 * difference instead of the entire, potentially very long, states.
	 *
	 * @param expected the expected state
	 * @param actual   the actual state
	 * @param clo      the command line options for the failure message
	 */
	private static void assertSameState(String expected, String actual, String clo) {
		if (expected.equals(actual))
			return;
		String[] exp = expected.split("\n");
		String[] act = actual.split("\n");
		String key = "";
		for (int n = 0; n < Math.min(exp.length, act.length); n++) {
			if (!exp[n].equals(act[n]))
				fail("states differ in '" + key + "' for '" + clo + "': expected " + exp[n].trim() + " but was "
						+ act[n].trim());
			if (exp[n].contains("<key>"))
				key = exp[n].replaceAll("<[^>]*>", "").trim();
		}
		fail("states differ in length for '" + clo + "'");
	}

	/**
	 * Runs that are saved, restored and resumed must end in exactly the same state
	 * as uninterrupted runs. The examples cover all types of models and
	 * <ul>
	 * <li>adaptive step sizes of ODE's,</li>
	 * <li>PDE's with time increments that do not divide the reporting interval and
	 * hence end with a shorter step,</li>
	 * <li>well-mixed populations, where scores are stored in lookup tables (outdated
	 * tables only matter for some update rules, hence the explicit options),</li>
	 * <li>modules without payoffs (SIR, LV), and</li>
	 * <li>interactions between two species (Mutual, LV), where scores depend on the
	 * traits of the other species.</li>
	 * </ul>
	 *
	 * @param clo the command line options
	 */
	@ParameterizedTest
	@ValueSource(strings = {
			// ODE
			"--module 2x2 --model ODE --init frequency 9,1 --paymatrix 1,0;1.25,0.25",
			CDL + "--model ODE --init frequency 6,2,2",
			"--module SIR --model ODE --init frequency 98,2,0",
			"--module LV --model ODE --birthrate 0.667:0 --deathrate 0:1 --comprate 0,1.333;-1,0 --init density 1:1",
			// SDE
			"--module 2x2 --model SDE --popsize 1000 --init frequency 1,1 --paymatrix 1,0;1.25,0.25",
			CDL + "--model SDE --popsize 1000 --init frequency 6,2,2",
			"--module SIR --model SDE --popsize 1000 --init frequency 90,10,0",
			// PDE
			CDL + "--model PDE --geometry n --init random 6,2,2",
			CDL + "--model PDE --geometry n --init random 6,2,2 --dt 0.03",
			"--module SIR --model PDE --geometry n --init random 98,2,0",
			"--module SIR --model PDE --geometry n --init random 98,2,0 --dt 0.07",
			"--module eMoran --model PDE --geometry n --fitness 1,1.5 --deathrate 0.5 --init random 95,4,1 --dt 0.03",
			// IBS, well-mixed
			"--module 2x2 --model IBS --geometry M --popsize 1000 --init frequency 1,1 --paymatrix 1,0;1.25,0.25",
			CDL + "--model IBS --geometry M --popsize 500 --init uniform --popupdate async --playerupdate thermal 0.1",
			CDL + "--model IBS --geometry M --popsize 500 --init uniform --popupdate sync --playerupdate thermal 0.1",
			"--module RSP --model IBS --geometry M --popsize 500 --init uniform --popupdate async --playerupdate imitate 0.1",
			"--module Mutual --model IBS --geometry M --popsize 500 --init uniform --popupdate async --playerupdate imitate 0.1",
			"--module Mutual --model IBS --geometry M --popsize 500 --init uniform --popupdate sync --playerupdate thermal 0.1",
			"--module SIR --model IBS --geometry M --popsize 1000 --init frequency 90,10,0",
			"--module LV --model IBS --birthrate 0.3:0.2 --deathrate 0.1:0.4 --comprate 0,0.75;-1.25,0 --init frequency 1,1 --popsize 1000",
			// IBS, structured
			CDL + "--model IBS --geometry n --popsize 900 --init uniform",
			"--module 2x2 --model IBS --geometry r4 --popsize 1000 --init frequency 1,1 --paymatrix 1,0;1.25,0.25",
			"--module SIR --model IBS --geometry m --popsize 900 --init frequency 90,10,0",
			"--module eMoran --model IBS --geometry n --popsize 900 --fitness 1,1.2 --deathrate 0.5 --init frequency 1,1,1",
			"--module cSD --model IBS --geometry M --popsize 1000" })
	void resumedRunIsIdentical(String clo) {
		EvoLudoJRE uninterrupted = start(clo);
		run(uninterrupted, STEPS);
		String saved = save(uninterrupted);
		run(uninterrupted, STEPS);
		String expected = save(uninterrupted);
		uninterrupted.unloadModule();
		assertNotEquals(saved, expected, "state did not change for '" + clo + "'");

		EvoLudoJRE resumed = restore(clo, saved);
		assertSameState(saved, save(resumed), clo);
		run(resumed, STEPS);
		assertSameState(expected, save(resumed), clo);
		resumed.unloadModule();
	}

	/**
	 * Runs that have converged must not move on after their state is restored.
	 *
	 * @param clo the command line options
	 */
	@ParameterizedTest
	@ValueSource(strings = {
			"--module 2x2 --model ODE --init frequency 9,1 --paymatrix 1,0;1.25,0.25",
			"--module SIR --model ODE --init frequency 98,2,0",
			"--module SIR --model SDE --popsize 200 --recover 0.3,0.2 --init frequency 198,2,0",
			"--module 2x2 --model PDE --geometry n --init random 9,1 --paymatrix 1,0;1.25,0.25",
			"--module SIR --model PDE --geometry n --init random 98,2,0",
			"--module 2x2 --model IBS --geometry M --popsize 100 --init frequency 1,1 --paymatrix 1,0;1.25,0.25" })
	void convergedRunStaysPut(String clo) {
		EvoLudoJRE engine = start(clo);
		Model model = engine.getModel();
		int steps = 0;
		while (model.next(model.getTimeStep()) && steps < MAX_STEPS)
			steps++;
		assertTrue(model.hasConverged(), "no convergence for '" + clo + "'");
		String saved = save(engine);
		engine.unloadModule();

		EvoLudoJRE restored = restore(clo, saved);
		model = restored.getModel();
		assertTrue(model.hasConverged(), "convergence not detected for '" + clo + "'");
		assertSameState(saved, save(restored), clo);
		double time = model.getTime();
		assertFalse(model.next(model.getTimeStep()), "converged model continues for '" + clo + "'");
		assertEquals(time, model.getTime(), "time advanced for '" + clo + "'");
		restored.unloadModule();
	}

	/**
	 * The command line option {@code --restore} must restore the state stored in a
	 * file, including the options stored with the state.
	 *
	 * @param dir the directory for the file with the state
	 * @throws IOException if writing the file failed
	 */
	@Test
	void restoreOptionRestoresFile(@TempDir Path dir) throws IOException {
		EvoLudoJRE engine = start(CDL + "--model IBS --geometry M --popsize 1000 --init uniform");
		run(engine, STEPS);
		Path file = dir.resolve("state.plist");
		Files.writeString(file, engine.encodeState());
		Model model = engine.getModel();
		double[] expected = new double[model.getNMean()];
		model.getMeanTraits(expected);

		EvoLudoJRE restored = createEngine("--restore " + file);
		assertTrue(restored.modelResetOrRestore(), "failed to restore from file");
		Model resumed = restored.getModel();
		double[] actual = new double[resumed.getNMean()];
		resumed.getMeanTraits(actual);
		assertEquals(model.getTime(), resumed.getTime());
		assertArrayEquals(expected, actual);
		engine.unloadModule();
		restored.unloadModule();
	}
}
