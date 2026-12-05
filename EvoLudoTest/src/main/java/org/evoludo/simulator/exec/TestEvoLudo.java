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

package org.evoludo.simulator.exec;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Scanner;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.EvoLudoJRE;
import org.evoludo.simulator.models.ModelType;
import org.evoludo.simulator.models.RunListener;
import org.evoludo.util.Plist;
import org.evoludo.util.PlistParser;

/**
 * TestEvoLudo is a test suite for EvoLudo. It generates test cases from a
 * generator file or directory and compares the results with reference files.
 * The test suite can be run in two modes: (1) generating test cases from a
 * generator file or directory, and (2) testing the generated or existing test
 * cases. The test suite accepts the following command line options:
 * <ul>
 * <li>{@code --generate <filename>}: read option sets from file and generate
 * test cases
 * <li>{@code --tests <directory>}: directory for storing/retrieving test cases
 * (defaults to references)
 * <li>{@code --references <directory>}: directory for storing/retrieving test
 * cases
 * <li>{@code --reports <directory>}: directory for storing failed test reports
 * <li>{@code --compress}: compress generated test files
 * <li>{@code --gui}: the test files hold states exported by a GUI, compare
 * them to the references without running the engine
 * <li>{@code --minor}: dump differences for minor failures
 * <li>{@code --verb}: verbose mode
 * <li>{@code --help}, {@code -h} or no arguments: this help screen
 * </ul>
 * 
 * @author Christoph Hauert
 */
public class TestEvoLudo implements RunListener {

	/**
	 * List of keys to exclude from test case comparisons.
	 */
	static final Collection<String> SHA_EXCLUDE = Arrays.asList("Export date", "Version", "JavaVersion", "CLO");

	/**
	 * The prefix to mark the beginning of the SHA hash in the filename.
	 */
	static final String SHA_PREFIX = "-SHA";

	/**
	 * Relaxed precision (one digit looser than {@code Plist}'s default) used when
	 * comparing SDE test results. SDE models draw many Gaussian random numbers
	 * per run via {@code Math.log} in the Box-Muller transform, which is not
	 * guaranteed to yield identical results across hardware and software
	 * implementations.
	 */
	static final int SDE_PRECISION_DIGITS = 9;

	/**
	 * Compare {@code plist} to {@code reference}, ignoring the keys in
	 * {@link #SHA_EXCLUDE} and using relaxed precision for SDE models. Keys in
	 * {@code plist} that are missing in {@code reference} are not differences,
	 * see {@link Plist#diff(Plist, Collection, int)}.
	 *
	 * @param plist     the {@code Plist} to check
	 * @param reference the reference {@code Plist}
	 * @return the number of differences
	 */
	private static int diff(Plist plist, Plist reference) {
		return plist.diff(reference, SHA_EXCLUDE,
				isSDE(reference) ? SDE_PRECISION_DIGITS : Plist.PRECISION_DIGITS);
	}

	/**
	 * Check whether the test described by {@code reference} is an SDE model.
	 * Note, {@code engine.getModel()} may not be available e.g. when
	 * comparing an already exported GUI/GWT state against its reference,
	 * without running the module locally.
	 *
	 * @param reference the reference {@code Plist} to inspect
	 * @return {@code true} if {@code reference} is an SDE model
	 */
	private static boolean isSDE(Plist reference) {
		return ModelType.SDE.toString().equals(reference.get("Model"));
	}

	/**
	 * Pointer to engine. Engine has EvoLudoJRE class but do not rely on JRE
	 * specifics.
	 */
	EvoLudoJRE engine;

	/**
	 * The output stream for reporting messages.
	 */
	PrintStream output = System.out;

	/**
	 * Time when the current test suite started.
	 */
	long suiteStartNanos;

	/**
	 * Time when the current test started.
	 */
	long testStartNanos;

	/**
	 * Label of the currently running test.
	 */
	String testLabel;

	/**
	 * Directory containing tests or for storing generated tests.
	 */
	File testsDir;

	/**
	 * Directory for storing reports of failed tests.
	 */
	File reportsDir;

	/**
	 * Directory with reference results.
	 */
	File referencesDir;

	/**
	 * Directory with generator scripts for tests.
	 */
	File generator;

	/**
	 * The flag to indicate whether to perform tests or generate test cases.
	 */
	boolean performTest;

	/**
	 * The flag to indicate whether tests are running.
	 */
	boolean isRunning;

	/**
	 * The flag to indicate whether to use compression for the generated test files.
	 */
	boolean useCompression = false;

	/**
	 * The flag to indicate whether the test files hold states that were exported
	 * by another front-end, in particular the GUI running in a browser, see
	 * {@code scripts/runtests.sh --gui}. In this mode the states are compared to
	 * the references as they are, i.e. without running the engine.
	 */
	boolean guiMode = false;

	/**
	 * The state of the replicate if it was generated elsewhere, see
	 * {@link #guiMode}, or {@code null} if the engine holds the state of the
	 * replicate. Used to dump reports of failed tests.
	 */
	String replicateState;

	/**
	 * The flag to indicate whether to dump differences for minor failures.
	 */
	boolean dumpMinor = false;

	/**
	 * The flag to indicate whether to run in verbose mode.
	 */
	boolean verbose = false;

	/**
	 * The flag to indicate whether to skip SHA checks.
	 */
	boolean skipSHA = false;

	/**
	 * The total number of tests.
	 */
	int nTests;

	/**
	 * The number of failed tests.
	 */
	int nTestFailures;

	/**
	 * The number of tests failing with minor errors.
	 */
	int nTestMinor;

	/**
	 * The number of tests with warnings. Excludes genuine failures - those are
	 * tracked separately in {@link #nTestFailures} and must not be double
	 * counted here, since the more severe classification takes precedence.
	 */
	int nTestWarnings;

	/**
	 * The number of tests where the SHA of the reference did not match the SHA
	 * of the result but the subsequent full comparison of the plists passed
	 * anyway, e.g. because the reference predates a change to what is included
	 * in the SHA. Excludes genuine failures - those are tracked separately in
	 * {@link #nTestFailures} and must not inflate this count.
	 */
	int nSHAMismatches;

	/**
	 * The number of stale or missing references successfully regenerated and
	 * re-verified during {@link #generate(File)} - whether stale because their
	 * content had changed or merely because the SHA embedded in their filename
	 * had. Purely informational: unlike {@link #nSHAMismatches}, it is not a
	 * subset of {@link #nTestFailures}, since regeneration replaces the
	 * reference with the freshly computed, known-good result before the one and
	 * only counted verification of that test runs - so a successful
	 * regeneration never leaves a trace in {@link #nTestFailures} to subtract
	 * from.
	 */
	int nRegenerated;

	/**
	 * Constructor for TestEvoLudo.
	 */
	public TestEvoLudo() {
		engine = new EvoLudoJRE();
		engine.getLogger().setLevel(Level.WARNING);
		// register as RunListener to receive milestone notifications
		engine.addRunListener(this);
	}

	/**
	 * Generate test cases from generator file or directory.
	 */
	public void generate() {
		if (generator.isDirectory()) {
			File[] gens = generator.listFiles((dir, name) -> name.endsWith(".clo"));
			for (File f : gens)
				generate(f);
		} else {
			generate(generator);
		}
	}

	/**
	 * Generate test cases from generator file {@code clo}.
	 * 
	 * @param clo the generator file
	 */
	protected void generate(File clo) {
		String filename = clo.getName();
		// strip extension
		filename = filename.substring(0, filename.lastIndexOf(".clo"));
		File exportDir = new File(
				referencesDir.getPath() + File.separator + filename);
		if (!exportDir.exists() && !exportDir.mkdir()) {
			logWarning("Generating: failed to make directory '" + exportDir.getPath() + "' - skipped.");
			return;
		}
		int nTest = 0;
		try (Scanner scanner = new Scanner(clo)) {
			while (scanner.hasNextLine()) {
				String cloLine = scanner.nextLine().trim();
				// skip comments and empty lines
				if (cloLine.isEmpty() || cloLine.startsWith("#"))
					continue;
				// time every test, including SHA matches; regenerated tests restart
				// the clock for their verification run in test(File)
				startTest(filename + "#" + (nTest + 1));
				// run module
				if (!runModule("Testing", cloLine)) {
					nTest++;
					continue;
				}
				// check result against references
				String result = engine.encodeState();
				Plist plist = PlistParser.parse(result);
				String dest = generateBasename(cloLine, ++nTest);
				String sha = sha256(plist, SHA_EXCLUDE);
				// locate an existing reference without touching any counters: the one
				// and only counted check for this test happens below, either as the
				// fast SHA-match pass or via test(ref) after regenerating. Using
				// checkReference() for this probe, as before, double-counted every
				// stale/missing test - once for the probe's own compareRuns() call and
				// once more for the re-verify - inflating nTests and printing every
				// pass/fail message twice.
				File existing = search(referencesDir, dest);
				if (existing != null) {
					String name = existing.getName();
					int idx = name.indexOf(SHA_PREFIX);
					String existingSha = name.substring(idx + SHA_PREFIX.length()).replace(".zip", "")
							.replace(".plist", "");
					if (existingSha.equals(sha)) {
						// reference already up to date, both content and filename
						nTests++;
						reportTestSuccess(name.substring(0, idx) + " SHA match!");
						continue;
					}
				}
				// stale (SHA mismatch) or missing reference - regenerate below. Whether
				// the content actually changed or only the SHA went stale (e.g. after a
				// change to what the hash covers) only matters for the diagnostic
				// message and nSHAMismatches/nTestMinor bookkeeping here; either way the
				// reference gets refreshed, so this uncounted check must not touch
				// nTests or nTestFailures, see above.
				boolean wasStale = inspectReference(existing, plist, dest);
				if (existing != null && !wasStale)
					continue;
				dest += SHA_PREFIX + sha + ".plist";
				File ref = writeReference(exportDir, dest, result);
				String name = ref.getName();
				int idx = name.indexOf(SHA_PREFIX);
				logOk(name.substring(0, idx) + ": test generated/updated.");
				// check test - the one and only counted verification for this test
				int nTestFailuresBeforeVerify = nTestFailures;
				test(ref);
				if (wasStale && nTestFailures == nTestFailuresBeforeVerify)
					nRegenerated++;
			}
		} catch (FileNotFoundException fnfe) {
			logWarning("file '" + clo + "' not found!");
		}
	}

	/**
	 * Inspects a reference before replacing it. Missing references require no
	 * action. Stale references are compared for diagnostics and moved to the
	 * reports directory before replacement.
	 *
	 * @param referenceFile the reference file, or {@code null} if none exists
	 * @param result        the generated state
	 * @param name          the reference base name
	 * @return {@code true} if a stale reference was inspected and quarantined;
	 *         {@code false} if no reference exists or it could not be moved
	 */
	private boolean inspectReference(File referenceFile, Plist result, String name) {
		if (referenceFile == null)
			return false;
		try {
			Plist reference = engine.readPlist(referenceFile.getAbsolutePath());
			int nIssues = diff(result, reference);
			if (nIssues == 0) {
				nSHAMismatches++;
				logWarning(name + " SHA mismatch! - no differences, refreshing reference...");
			} else if (nIssues == result.getNMinor()) {
				nTestMinor++;
				logWarning(name + " SHA mismatch! - minor (likely numerical) differences, refreshing reference...");
			} else {
				logWarning(name + " SHA mismatch! - content changed, refreshing reference...");
			}
		} catch (Exception e) {
			logWarning(name + " SHA mismatch! - refreshing reference...");
		}
		String ext = ".plist" + (referenceFile.getName().endsWith(".zip") ? ".zip" : "");
		try {
			Files.move(referenceFile.toPath(), uniqueReportPath(name + "-old", ext));
			return true;
		} catch (IOException e) {
			logError("failed to move '" + referencesDir + File.separator + name
					+ "' to '" + reportsDir + File.separator + name + "'.");
			return false;
		}
	}

	/**
	 * Writes a generated reference, optionally with ZIP compression.
	 *
	 * @param exportDir the directory for the new reference
	 * @param name      the reference file name
	 * @param state     the encoded state to write
	 * @return the reference file, even if writing failed
	 */
	private File writeReference(File exportDir, String name, String state) {
		File reference = exportDir.toPath().resolve(name + (useCompression ? ".zip" : "")).toFile();
		try {
			if (useCompression) {
				try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(reference))) {
					zos.putNextEntry(new ZipEntry(name));
					zos.write(state.getBytes());
				}
			} else {
				try (FileOutputStream fos = new FileOutputStream(reference)) {
					fos.write(state.getBytes());
				}
			}
		} catch (FileNotFoundException e) {
			logError("failed to open '" + name + "' for writing.");
			nTestFailures++;
		} catch (IOException e) {
			logError("failed to write to '" + name + "'.");
			nTestFailures++;
		}
		return reference;
	}

	/**
	 * Test all files in directory {@code dir}. This directory can either contain
	 * test files or files for generating them. In either case the test output is
	 * compared to the reference files.
	 * 
	 * @param dir the directory with test files
	 */
	public void test(File dir) {
		if (dir.isDirectory()) {
			File[] tests = dir.listFiles();
			Arrays.sort(tests);
			for (File test : tests)
				test(test);
			return;
		}
		// dir is file
		String parent = (dir.getParentFile() != null ? dir.getParentFile().getName() + File.separator : "");
		// test plist or clo files
		String filename = dir.getName();
		String ext = filename.substring(filename.lastIndexOf('.'));
		if (ext.equals(".plist") || ext.equals(".zip")) {
			if (guiMode) {
				testGUI(dir, parent);
				return;
			}
			String name = dir.getName();
			int idx = name.indexOf(SHA_PREFIX);
			startTest(parent + name.substring(0, idx));
			Plist reference = engine.readPlist(dir.getAbsolutePath());
			if (reference.isEmpty())
				return;
			String clo = (String) reference.get("CLO");
			// run module
			if (runModule("Testing", clo)) {
				Plist result = PlistParser.parse(engine.encodeState());
				compareRuns(dir, reference, result);
			}
		} else if (ext.equals(".clo")) {
			// derive reference from clo string
			int nTest = 0;
			try {
				Scanner scanner = new Scanner(dir);
				while (scanner.hasNextLine()) {
					String clo = scanner.nextLine().trim();
					// skip comments and empty lines
					if (clo.isEmpty() || clo.startsWith("#"))
						continue;
					startTest(dir.getName() + "#" + (nTest + 1));
					// run module
					if (!runModule("Testing", clo)) {
						nTest++;
						continue;
					}
					// check result against references
					Plist result = PlistParser.parse(engine.encodeState());
					String refname = generateBasename(clo, ++nTest);
					if (checkReference(referencesDir, result, refname) == referencesDir)
						logWarning("reference file '" + refname + "' not found - generate references first!");
				}
				scanner.close();
			} catch (FileNotFoundException fnfe) {
				logWarning("file '" + dir + "' not found!");
			}
		} else {
			// unknown extension
		}
	}

	/**
	 * Compare the state in the file {@code plist} to its reference. In contrast to
	 * {@link #test(File)} the state is not generated by running the engine but was
	 * exported by another front-end, in particular the GUI running in a browser,
	 * see {@code scripts/runtests.sh --gui}. The name of {@code plist}, without the
	 * extension, must match the name of the reference file, without the SHA and
	 * the extension.
	 *
	 * @param plist  the file with the exported state
	 * @param parent the name of the directory holding {@code plist}
	 */
	private void testGUI(File plist, String parent) {
		String name = plist.getName();
		String base = name.substring(0, name.indexOf(".plist"));
		startTest(parent + base);
		Plist result = engine.readPlist(plist.getAbsolutePath());
		if (result.isEmpty()) {
			nTests++;
			nTestFailures++;
			reportTestFailure(base + ": failed to read exported state - review!");
			return;
		}
		try {
			// keep the exported state around to dump reports of failed tests
			replicateState = new String(Files.readAllBytes(plist.toPath()));
		} catch (IOException e) {
			replicateState = null;
		}
		if (checkReference(referencesDir, result, base) == referencesDir) {
			nTests++;
			nTestFailures++;
			reportTestFailure("reference file '" + base + "' not found - generate references first!");
		}
		replicateState = null;
	}

	/**
	 * Compute the SHA-256 hash of the {@code plist}, excluding the keys in
	 * {@code exclude}.
	 * <p>
	 * <strong>Note:</strong> excluded keys are removed. Some keys are legitimately
	 * absent on one platform (e.g. {@code JavaVersion} is never written by the GWT
	 * front-end).
	 *
	 * @param plist   the property list to hash
	 * @param exclude the keys to exclude from the hash
	 * @return the SHA-256 hash as a hexadecimal string
	 */
	public static String sha256(Plist plist, Collection<String> exclude) {
		HashMap<String, Object> original = new HashMap<>();
		for (String key : exclude) {
			if (plist.containsKey(key))
				original.put(key, plist.remove(key));
		}
		String sha = "";
		try {
			sha = hashSHA256(plist);
		} catch (IOException | NoSuchAlgorithmException e) {
			e.printStackTrace();
		} finally {
			// restore original state
			plist.putAll(original);
		}
		return sha;
	}

	/**
	 * Compute SHA-256 hash of serializable object {@code obj}.
	 *
	 * @param obj the object to hash
	 * @return the SHA-256 hash as a hexadecimal string
	 * @throws IOException              if an I/O error occurs
	 * @throws NoSuchAlgorithmException if SHA-256 is not supported
	 */
	public static String hashSHA256(Object obj) throws IOException, NoSuchAlgorithmException {
		try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
				ObjectOutputStream oos = new ObjectOutputStream(bos)) {
			oos.writeObject(obj);
			oos.flush();
			byte[] objectBytes = bos.toByteArray();

			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] shaHash = digest.digest(objectBytes);
			StringBuilder sb = new StringBuilder();
			for (byte b : shaHash) {
				sb.append(String.format("%02x", b));
			}
			return sb.toString();
		}
	}

	/**
	 * Generate the base name for tests from command line options {@code clo} and
	 * index {@code idx}.
	 * 
	 * @param clo the command line options
	 * @param idx the index of the test
	 * @return the base filename
	 */
	private String generateBasename(String clo, int idx) {
		String module = engine.getModule().getKey();
		String model = engine.getModel().getType().getKey();
		String cloName = "--" + engine.cloExport.getName();
		int exportIdx = clo.indexOf(cloName);
		if (exportIdx < 0)
			return module + "-" + idx + "-" + model;

		exportIdx += cloName.length();
		int exportEnd = clo.indexOf("--", exportIdx);
		if (exportEnd < 0)
			exportEnd = clo.length();
		String name = clo.substring(exportIdx, exportEnd).strip();
		name = name.replace(".plist", "").replace(".zip", "");
		return name;
	}

	/**
	 * Strip export option from command line options {@code clo}.
	 * 
	 * @param clo the command line options
	 * @return the stripped command line options
	 */
	private String stripExport(String clo) {
		int expidx;
		String cloName = "--" + engine.cloExport.getName();
		while ((expidx = clo.indexOf(cloName)) >= 0) {
			String stripped = clo.substring(0, expidx).trim();
			int expendidx = clo.indexOf("--", expidx + cloName.length());
			if (expendidx >= 0)
				stripped += " " + clo.substring(expendidx);
			clo = stripped;
		}
		return clo;
	}

	/**
	 * Load and run module with parameters {@code clo}. The options {@code --seed 0}
	 * is prepended and {@code --delay 0} is appended to {@code clo}. Because for
	 * options that are specified multiple times the latter takes precedence, this
	 * ensures that the results are reproducible with potentially custom seeds and
	 * also run at full speed. Returns {@code false} if the module didn't run and
	 * hence no export was generated, even if requested with the {@code --export}
	 * option. This happens for example with {@code --timestop 0}.
	 * 
	 * @param task the task that is running (generating or testing)
	 * @param clo  the command line options for running the module
	 * @return {@code true} if the module ran successfully
	 */
	private boolean runModule(String task, String clo) {
		engine.addCLOProvider(engine);
		engine.unloadModule();
		// set command line options of test to generate
		// prepend --seed 0 to ensure fixed seed; append --delay 0 to run at full speed.
		// note, later instances of repeated options take precedence.
		engine.setCLO("--seed 0 " + stripExport(clo) + " --delay 0");
		int issues = engine.parseCLO();
		if (issues > 0) {
			reportTestFailure(
					currentTestLabel(task) + ": " + issues + " parsing issues with command line arguments - review!");
			nTestFailures++;
			nTests++;
			return false;
		}
		engine.setSuspended(true);
		// reset/run module
		engine.modelReset();
		// if --generation 0 then reset cleared the --run flag, i.e. engine
		// no longer in suspended mode and needs no nudge to save state.
		isRunning = engine.isSuspended();
		// wait for test case generation to finish
		while (isRunning) {
			synchronized (this) {
				engine.run();
				// logMessage(task + ": engine running, waiting to finish...");
				try {
					wait();
				} catch (InterruptedException e) {
					logWarning(task + ": resuming.");
					break;
				}
			}
		}
		return true;
	}

	/**
	 * Compare reference output {@code reference} with the output of the test
	 * {@code replicate} and generate a report if differences are found. The
	 * reference is stored in {@code refname}. The method returns {@code true} if
	 * the test passed.
	 * 
	 * @param refname   the name of the reference file
	 * @param reference the reference {@code Plist}
	 * @param replicate the replicate {@code Plist}
	 * @return {@code true} if the test passed
	 */
	private boolean compareRuns(File refname, Plist reference, Plist replicate) {
		nTests++;
		// create 'plist' of current state and compare to 'reference'
		// ignore some plist entries
		int nIssues = diff(replicate, reference);
		// check option strings only if some tests failed; report as a diagnostic
		// but don't tally separately - the test is already counted as a failure
		// below, and the more severe classification takes precedence
		if (replicate.getNMajor() > 0) {
			String rclo = (String) reference.get("CLO");
			String mclo = (String) replicate.get("CLO");
			if (!rclo.equals(mclo))
				logWarning("CLO strings differ!\n me: " + mclo + "\nref: " + rclo);
		}
		int nMinor = replicate.getNMinor();
		String msg;
		ConsoleColors color;
		if (nIssues == 0) {
			// no diffs found
			msg = "passed!";
			color = ConsoleColors.GREEN;
		} else {
			if (nIssues == nMinor) {
				// only minor diffs found
				msg = "found " + nMinor + " minor differences (likely numerical rounding)";
				color = ConsoleColors.YELLOW;
			} else {
				// at least some serious diffs found
				if (replicate.failfast()) {
					msg = "failed";
				} else {
					msg = "found " + nIssues + " differences for options '" + replicate.get("CLO") + "'";
					if (nMinor > 0)
						msg += " (with " + nMinor + " minor numerical)";
				}
				msg += " - review!";
				color = ConsoleColors.RED;
			}
		}
		String name = refname.getName();
		int idx = name.indexOf(SHA_PREFIX);
		msg = name.substring(0, idx) + " " + msg;
		switch (color) {
			case GREEN:
				reportTestSuccess(msg);
				break;
			case YELLOW:
				reportTestWarning(msg);
				break;
			case RED:
				reportTestFailure(msg);
				break;
			default:
				logMessage(msg);
		}
		if (nIssues == 0)
			return true;
		if (replicate.failfast())
			return false;
		String javaref = (String) reference.get("JavaVersion");
		String javarep = (String) replicate.get("JavaVersion");
		// note: replicate has no JavaVersion in guiMode (states exported by the
		// browser, not a JRE) - nothing to compare, and hence nothing to warn about
		if (javaref != null && javarep != null && !javaref.equals(javarep))
			logWarning("JRE versions differ - me: " + javarep + ", ref: " + javaref);
		String ext;
		String report = reportsDir.getAbsolutePath() + File.separator + refname.getName();
		if (nIssues == nMinor) {
			nTestMinor++;
			if (!dumpMinor)
				return false;
			ext = "-minor";
		} else {
			nTestFailures++;
			ext = "-failed";
		}
		if (replicateState == null) {
			engine.exportState(report.substring(0, report.lastIndexOf(".plist")) + ext + ".plist");
			return false;
		}
		// the state was generated elsewhere, see testGUI(File, String), and the
		// engine has nothing to export
		String dump = refname.getName();
		dump = dump.substring(0, dump.indexOf(".plist")) + ext;
		Path path = uniqueReportPath(dump, ".plist");
		try {
			Files.write(path, replicateState.getBytes());
		} catch (IOException e) {
			logError("failed to write report '" + path + "'.");
		}
		return false;
	}

	/**
	 * Search for reference file with the name base {@code refbasename} (no SHA, no
	 * extensions) in directory {@code references}. If {@code refbasename} is found
	 * verify the results in the plist {@code result}.
	 * 
	 * @param references  the directory with reference files
	 * @param result      the {@code Plist} with the results
	 * @param refbasename the base name of the reference file (if it exists)
	 * @return if verification successful return {@code File} pointing to reference;
	 *         if unsuccesssful return {@code null}; and if reference file not found
	 *         return {@code references}
	 */
	private File checkReference(File references, Plist result, String refbasename) {
		File ref = search(references, refbasename);
		if (ref == null) {
			// no reference file found
			return references;
		}
		String name = ref.getName();
		int idx = name.indexOf(SHA_PREFIX);
		boolean shaMismatch = false;
		if (!skipSHA || idx < 0) {
			// skip SHA check or no SHA in name
			String shaReference = name.substring(idx + SHA_PREFIX.length()).replace(".zip", "").replace(".plist", "");
			String shaResult = sha256(result, SHA_EXCLUDE);
			if (shaResult.equals(shaReference)) {
				nTests++;
				reportTestSuccess(name.substring(0, idx) + " SHA match!");
				return ref;
			}
			shaMismatch = true;
			logWarning("Testing: " + name.substring(0, idx) + " SHA mismatch! - comparing plists...");
		}
		// compare plists
		Plist reference;
		try {
			reference = engine.readPlist(ref.getAbsolutePath());
		} catch (Exception e) {
			// failed to read reference file
			nTests++;
			nTestFailures++;
			reportTestFailure("failed to read reference file '" + ref.getAbsolutePath() + "'.");
			return null;
		}
		if (compareRuns(ref, reference, result)) {
			// the plists agree despite the SHA mismatch - benign, e.g. a reference
			// predating a change to what is included in the SHA; a genuine failure
			// is tracked separately, in nTestFailures, and must not inflate this count
			if (shaMismatch)
				nSHAMismatches++;
			return ref;
		}
		return null;
	}

	/**
	 * Recursively search for a file whose name starts with {@code search} in
	 * directory {@code file}.
	 * 
	 * @param file   the directory to search
	 * @param search the name of the file to search for
	 * @return the file if found, otherwise {@code null}
	 */
	private static File search(File file, String search) {
		if (file.isDirectory()) {
			for (File f : file.listFiles()) {
				File hit = search(f, search);
				if (hit != null)
					return hit;
			}
		}
		String name = file.getName();
		int idx = name.indexOf(SHA_PREFIX);
		if (idx >= 0)
			name = name.substring(0, idx);
		if (name.equals(search))
			return file;
		return null;
	}

	/**
	 * Find a path in {@link #reportsDir} named {@code base + ext} for
	 * quarantining a stale reference file. If that name is already taken - e.g.
	 * by a leftover from an earlier failed generation attempt - append
	 * "-1", "-2", ... before {@code ext} until a free name is found, matching
	 * the numbering convention used elsewhere for report dumps (e.g.
	 * "-failed-1.plist").
	 *
	 * @param base the base name of the file, without extension
	 * @param ext  the extension to append, including the leading dot (e.g.
	 *             ".plist" or ".plist.zip")
	 * @return a path in {@link #reportsDir} that does not yet exist
	 */
	private Path uniqueReportPath(String base, String ext) {
		File dst = new File(reportsDir.getPath() + File.separator + base + ext);
		int counter = 0;
		while (dst.exists())
			dst = new File(reportsDir.getPath() + File.separator + base + "-" + (++counter) + ext);
		return dst.toPath();
	}

	@Override
	public synchronized void modelStopped() {
		isRunning = false;
		notifyAll();
	}

	/**
	 * Generate or run all tests.
	 * 
	 * @return {@code true} if successful
	 */
	public boolean run() {
		suiteStartNanos = System.nanoTime();
		testStartNanos = 0L;
		testLabel = null;
		nTests = 0;
		nTestFailures = 0;
		nTestMinor = 0;
		nTestWarnings = 0;
		nSHAMismatches = 0;
		nRegenerated = 0;
		if (performTest) {
			test(testsDir);
			logTitle("Tests completed.");
		} else {
			generate();
			logTitle("Generating completed.");
		}
		if (nSHAMismatches > 0)
			logWarning(nSHAMismatches + " out of " + nTests
					+ " tests had a SHA mismatch only.");
		if (nTestWarnings > 0)
			logWarning(nTestWarnings + " out of " + nTests + " tests had warnings.");
		if (nTestMinor > 0)
			logWarning(nTestMinor + " out of " + nTests
					+ " tests had minor (likely numerical) issues.");
		if (nTestFailures > 0)
			logError(nTestFailures + " out of " + nTests + " tests had errors.");
		if (nRegenerated > 0)
			logOk("REGENERATED: " + nRegenerated + " out of " + nTests
					+ " tests successfully regenerated.");
		if (nTests != nTestFailures)
			logOk((nTests - nTestFailures) + " out of " + nTests
					+ " tests successfully passed.");
		if (nTestFailures > 0 || nTestMinor > 0 || nTestWarnings > 0)
			logTitle("Review issues carefully!");
		return (nTestFailures == 0);
	}

	/**
	 * Parse the command line options.
	 * 
	 * @param args the command line options
	 */
	public void parse(String[] args) {
		// test suite accepts several arguments:
		// --generate <filename>: read option sets from file and generate test cases
		// --tests <directory>: directory for storing/retrieving test cases
		// --reports <directory>: directory for storing failed test reports
		// --compress: compress generated test files
		// --gui: tests hold states exported by a GUI, compare them as they are
		// --verb: verbose mode
		// --minor: dump differences for minor failures as well
		// --help, -h or no arguments: help screen
		reportsDir = null;
		int nArgs = args.length;
		if (nArgs == 0)
			help();
		for (int i = 0; i < nArgs; i++) {
			String arg = args[i];
			// print help and exit
			if (arg.startsWith("-h") || arg.startsWith("--help"))
				help();
			// compress generated test files
			if (arg.startsWith("--comp")) {
				useCompression = true;
				continue;
			}
			// test files hold states exported by a GUI
			if (arg.startsWith("--gui")) {
				guiMode = true;
				continue;
			}
			// generate test cases from file or directory
			if (arg.startsWith("--generate")) {
				if (i + 1 == nArgs) {
					logError("generate: filename missing.");
					engine.exit(1);
				}
				// ask for confirmation to proceed
				Scanner scanner = new Scanner(System.in);
				System.out.print("Do you really want to generate new reference data (yes/No): ");
				String confirmation = scanner.nextLine();
				scanner.close();
				if (!confirmation.equalsIgnoreCase("yes")) {
					logError("Generation of reference data aborted.");
					engine.exit(-1);
				}
				// open file or directory
				arg = args[++i];
				generator = FileSystems.getDefault().getPath(arg).toFile();
				if (!generator.canRead()) {
					logError("generate: failed to read '" + generator.getPath() + "'");
					// e.printStackTrace(); // for debugging
					engine.exit(1);
				}
				continue;
			}
			// directory for retrieving references
			if (arg.startsWith("--ref")) {
				if (i + 1 == nArgs) {
					logError("references: references file/directory name missing.");
					engine.exit(1);
				}
				// check directory
				arg = args[++i];
				Path refs = FileSystems.getDefault().getPath(arg);
				if (!refs.toFile().exists()) {
					logError("references: file/directory '" + arg + "' not found.");
					engine.exit(1);
				}
				referencesDir = refs.toFile();
				continue;
			}
			// directory for storing/retrieving tests
			if (arg.startsWith("--test")) {
				if (i + 1 == nArgs) {
					logError("test: file/directory name missing.");
					engine.exit(1);
				}
				// check directory
				arg = args[++i];
				Path tests = FileSystems.getDefault().getPath(arg);
				if (!tests.toFile().exists()) {
					logError("test: file/directory '" + arg + "' not found.");
					engine.exit(1);
				}
				testsDir = tests.toFile();
				continue;
			}
			// directory for storing failed test reports
			if (arg.startsWith("--report")) {
				if (i + 1 == nArgs) {
					logError("report: file/directory name missing.");
					engine.exit(1);
				}
				// check directory
				arg = args[++i];
				Path reports = FileSystems.getDefault().getPath(arg);
				reportsDir = new File(reports.toFile().getPath());
				continue;
			}
			// dump differences for minor failures
			if (arg.startsWith("--minor")) {
				dumpMinor = true;
				continue;
			}
			// verbose mode
			if (arg.startsWith("--verb")) {
				verbose = true;
				engine.getLogger().setLevel(Level.INFO);
				continue;
			}
			// skip SHA checks
			if (arg.startsWith("--nosha")) {
				skipSHA = true;
			}
		}
		if (testsDir == null)
			testsDir = referencesDir;
		if (referencesDir == null)
			referencesDir = testsDir;
		if (reportsDir == null)
			reportsDir = testsDir.isDirectory() ? new File(testsDir.getPath()) : new File(".");
		if (generator != null) {
			// for generating reference tests, generator file/directory must be readable and
			// the reference directory must exist and must be writable
			if (generator != null && !generator.canRead()) {
				logError("directory with generator scripts is not readable.");
				engine.exit(1);
			}
			if (referencesDir == null) {
				logError("directory for generated references missing - use --references <directory>.");
				engine.exit(1);
			}
			if (!referencesDir.canWrite()) {
				logError("directory for generated references is not writable.");
				engine.exit(1);
			}
		} else {
			// for testing the directory to the reference files must exist and be readable
			if (referencesDir == null) {
				logError("no references found. use --references <file|dir>.");
				engine.exit(1);
			}
			if (!referencesDir.canRead()) {
				logError("reference directory '" + referencesDir.getPath() + "' not readable.");
				engine.exit(1);
			}
			if (testsDir == null) {
				logError("no tests found. use --tests <file|dir> or --references <file|dir>.");
				engine.exit(1);
			}
			if (!testsDir.canRead()) {
				logError("test/reference directory '" + testsDir.getPath() + "' not readable.");
				engine.exit(1);
			}
		}
		// for generating and testing, the directory for reports must exist and be
		// writeable; the caller is responsible for creating it (e.g. so that
		// concurrent test runs sharing one reports directory don't race on its
		// creation)
		if (reportsDir != null && !reportsDir.exists()) {
			logError("report directory '" + reportsDir.getPath() + "' does not exist.");
			engine.exit(1);
		}
		if (reportsDir != null && !reportsDir.canWrite()) {
			logError("report directory '" + reportsDir.getPath() + "' not writable.");
			engine.exit(1);
		}
		performTest = (generator == null);
	}

	/**
	 * Print help screen.
	 */
	public void help() {
		logMessage(
				"EvoLudo tests: " + engine.getVersion() + //
						"\nUsage: java -jar TestEvoLudo.jar with options\n" + //
						"       --generate <directory|file>: generate test files from option sets\n" + //
						"       --tests <directory|file>: test files (defaults to references)\n" + //
						"       --references <directory>: directory for storing/retrieving test cases\n" + //
						"       --reports  <directory>: directory to store reports of failed tests\n" + //
						"       --compress: compress generated test files\n" + //
						"       --gui: tests hold states exported by a GUI, compare as they are\n" + //
						"       --minor: dump differences for minor failures\n" + //
						"       --verb: verbose mode\n" + //
						"       --nosha: disable SHA checks\n" + //
						"       --help, -h or no arguments: this help screen");
		engine.exit(0);
	}

	/**
	 * Entry point for test routines of EvoLudo.
	 * 
	 * @param args the string of command line arguments
	 */
	public static void main(final String[] args) {
		TestEvoLudo testSuite = new TestEvoLudo();
		testSuite.parse(args);
		boolean success = testSuite.run();
		testSuite.engine.exit(success ? 0 : 2);
	}

	/**
	 * Log message to console.
	 * 
	 * @param msg the message to log
	 */
	public void logMessage(String msg) {
		output.println(msg);
	}

	/**
	 * Log bold message to console.
	 * 
	 * @param msg the message to log
	 */
	public void logTitle(String msg) {
		logMessage(ConsoleColors.BLACK_BOLD + msg + ConsoleColors.RESET);
	}

	/**
	 * Log message in green color to console.
	 * 
	 * @param msg the message to log
	 */
	public void logOk(String msg) {
		logMessage(ConsoleColors.GREEN + msg + ConsoleColors.RESET);
	}

	/**
	 * Log warning message in yellow color to console.
	 * 
	 * @param msg the warning to log
	 */
	public void logWarning(String msg) {
		logMessage(ConsoleColors.YELLOW + EvoLudo.LOG_LABEL_WARNING + msg + ConsoleColors.RESET);
	}

	/**
	 * Log error message in red color to console.
	 * 
	 * @param msg the error to log
	 */
	public void logError(String msg) {
		logMessage(ConsoleColors.RED + EvoLudo.LOG_LABEL_ERROR + msg + ConsoleColors.RESET);
	}

	/**
	 * Start timing the current test.
	 * 
	 * @param label the label of the test
	 */
	private void startTest(String label) {
		testLabel = label;
		testStartNanos = System.nanoTime();
	}

	/**
	 * Return label of current test or fallback if none is set.
	 * 
	 * @param fallback the fallback label
	 * @return the label of the current test
	 */
	private String currentTestLabel(String fallback) {
		return (testLabel == null || testLabel.isBlank()) ? fallback : testLabel;
	}

	/**
	 * Report successful test result and timing.
	 * 
	 * @param msg the success message
	 */
	private void reportTestSuccess(String msg) {
		logOk("Success: " + msg);
		printTestTiming();
	}

	/**
	 * Report warning test result and timing.
	 * 
	 * @param msg the warning message
	 */
	private void reportTestWarning(String msg) {
		logWarning(msg);
		printTestTiming();
	}

	/**
	 * Report failed test result and timing.
	 * 
	 * @param msg the failure message
	 */
	private void reportTestFailure(String msg) {
		logError("Failure: " + msg);
		printTestTiming();
	}

	/**
	 * Print timing information for current test and total elapsed test-suite time.
	 */
	private void printTestTiming() {
		if (testStartNanos <= 0L || suiteStartNanos <= 0L)
			return;
		long now = System.nanoTime();
		logMessage("Time: " + formatDuration(now - testStartNanos) + "   Total: "
				+ formatDuration(now - suiteStartNanos));
		testStartNanos = 0L;
		testLabel = null;
	}

	/**
	 * Format elapsed nanoseconds as {@code h:mm:ss.mmm}.
	 * 
	 * @param durationNanos the elapsed duration in nanoseconds
	 * @return the formatted duration
	 */
	private String formatDuration(long durationNanos) {
		long durationMillis = durationNanos / 1_000_000L;
		long durationSeconds = durationMillis / 1000L;
		long durationMinutes = durationSeconds / 60L;
		long durationHours = durationMinutes / 60L;
		DecimalFormat twoDigits = new DecimalFormat("00");
		DecimalFormat threeDigits = new DecimalFormat("000");
		return durationHours + ":" + twoDigits.format(durationMinutes % 60L) + ":"
				+ twoDigits.format(durationSeconds % 60L) + "." + threeDigits.format(durationMillis % 1000L);
	}

	/**
	 * The control codes for changing the style of the console output.
	 */
	enum ConsoleColors {

		/**
		 * Reset all styling.
		 */
		RESET("\033[0m"),

		/**
		 * Black color. Regular font, no background.
		 */
		BLACK("\033[0;30m"),

		/**
		 * Red color. Regular font, no background.
		 */
		RED("\033[0;31m"),

		/**
		 * Green color. Regular font, no background.
		 */
		GREEN("\033[0;32m"),

		/**
		 * Yellow color. Regular font, no background.
		 */
		YELLOW("\033[0;33m"),

		/**
		 * Blue color. Regular font, no background.
		 */
		BLUE("\033[0;34m"),

		/**
		 * Magenta color. Regular font, no background.
		 */
		MAGENTA("\033[0;35m"),

		/**
		 * Cyan color. Regular font, no background.
		 */
		CYAN("\033[0;36m"),

		/**
		 * White color. Regular font, no background.
		 */
		WHITE("\033[0;37m"),

		/**
		 * Black color. Bold font, no background.
		 */
		BLACK_BOLD("\033[1;30m"),

		/**
		 * Red color. Bold font, no background.
		 */
		RED_BOLD("\033[1;31m"),

		/**
		 * Green color. Bold font, no background.
		 */
		GREEN_BOLD("\033[1;32m"),

		/**
		 * Yellow color. Bold font, no background.
		 */
		YELLOW_BOLD("\033[1;33m"),

		/**
		 * Blue color. Bold font, no background.
		 */
		BLUE_BOLD("\033[1;34m"),

		/**
		 * Magenta color. Bold font, no background.
		 */
		MAGENTA_BOLD("\033[1;35m"),

		/**
		 * Cyan color. Bold font, no background.
		 */
		CYAN_BOLD("\033[1;36m"),

		/**
		 * White color. Bold font, no background.
		 */
		WHITE_BOLD("\033[1;37m"),

		/**
		 * Black color. Underlined, no background.
		 */
		BLACK_UNDERLINED("\033[4;30m"),

		/**
		 * Red color. Underlined, no background.
		 */
		RED_UNDERLINED("\033[4;31m"),

		/**
		 * Green color. Underlined, no background.
		 */
		GREEN_UNDERLINED("\033[4;32m"),

		/**
		 * Yellow color. Underlined, no background.
		 */
		YELLOW_UNDERLINED("\033[4;33m"),

		/**
		 * Blue color. Underlined, no background.
		 */
		BLUE_UNDERLINED("\033[4;34m"),

		/**
		 * Magenta color. Underlined, no background.
		 */
		MAGENTA_UNDERLINED("\033[4;35m"),

		/**
		 * Cyan color. Underlined, no background.
		 */
		CYAN_UNDERLINED("\033[4;36m"),

		/**
		 * White color. Underlined, no background.
		 */
		WHITE_UNDERLINED("\033[4;37m"),

		/**
		 * Black background color.
		 */
		BLACK_BACKGROUND("\033[40m"),

		/**
		 * Red background color.
		 */
		RED_BACKGROUND("\033[41m"),

		/**
		 * Green background color.
		 */
		GREEN_BACKGROUND("\033[42m"),

		/**
		 * Yellow background color.
		 */
		YELLOW_BACKGROUND("\033[43m"),

		/**
		 * Blue background color.
		 */
		BLUE_BACKGROUND("\033[44m"),

		/**
		 * Magenta background color.
		 */
		MAGENTA_BACKGROUND("\033[45m"),

		/**
		 * Cyan background color.
		 */
		CYAN_BACKGROUND("\033[46m"),

		/**
		 * White background color.
		 */
		WHITE_BACKGROUND("\033[47m"),

		/**
		 * Black high intensity color. Regular font, no background.
		 */
		BLACK_BRIGHT("\033[0;90m"),

		/**
		 * Red high intensity color. Regular font, no background.
		 */
		RED_BRIGHT("\033[0;91m"),

		/**
		 * Green high intensity color. Regular font, no background.
		 */
		GREEN_BRIGHT("\033[0;92m"),

		/**
		 * Yellow high intensity color. Regular font, no background.
		 */
		YELLOW_BRIGHT("\033[0;93m"),

		/**
		 * Blue high intensity color. Regular font, no background.
		 */
		BLUE_BRIGHT("\033[0;94m"),

		/**
		 * Magenta high intensity color. Regular font, no background.
		 */
		MAGENTA_BRIGHT("\033[0;95m"),

		/**
		 * Cyan high intensity color. Regular font, no background.
		 */
		CYAN_BRIGHT("\033[0;96m"),

		/**
		 * White high intensity color. Regular font, no background.
		 */
		WHITE_BRIGHT("\033[0;97m"),

		/**
		 * Black high intensity color. Bold font, no background.
		 */
		BLACK_BOLD_BRIGHT("\033[1;90m"),

		/**
		 * Red high intensity color. Bold font, no background.
		 */
		RED_BOLD_BRIGHT("\033[1;91m"),

		/**
		 * Green high intensity color. Bold font, no background.
		 */
		GREEN_BOLD_BRIGHT("\033[1;92m"),

		/**
		 * Yellow high intensity color. Bold font, no background.
		 */
		YELLOW_BOLD_BRIGHT("\033[1;93m"),

		/**
		 * Blue high intensity color. Bold font, no background.
		 */
		BLUE_BOLD_BRIGHT("\033[1;94m"),

		/**
		 * Magenta high intensity color. Bold font, no background.
		 */
		MAGENTA_BOLD_BRIGHT("\033[1;95m"),

		/**
		 * Cyan high intensity color. Bold font, no background.
		 */
		CYAN_BOLD_BRIGHT("\033[1;96m"),

		/**
		 * White high intensity color. Bold font, no background.
		 */
		WHITE_BOLD_BRIGHT("\033[1;97m"),

		/**
		 * Black high intensity background.
		 */
		BLACK_BACKGROUND_BRIGHT("\033[0;100m"),

		/**
		 * Red high intensity background.
		 */
		RED_BACKGROUND_BRIGHT("\033[0;101m"),

		/**
		 * Green high intensity background.
		 */
		GREEN_BACKGROUND_BRIGHT("\033[0;102m"),

		/**
		 * Yellow high intensity background.
		 */
		YELLOW_BACKGROUND_BRIGHT("\033[0;103m"),

		/**
		 * Blue high intensity background.
		 */
		BLUE_BACKGROUND_BRIGHT("\033[0;104m"),

		/**
		 * Magenta high intensity background.
		 */
		MAGENTA_BACKGROUND_BRIGHT("\033[0;105m"),

		/**
		 * Cyan high intensity background.
		 */
		CYAN_BACKGROUND_BRIGHT("\033[0;106m"),

		/**
		 * White high intensity background.
		 */
		WHITE_BACKGROUND_BRIGHT("\033[0;107m");

		/**
		 * The style code.
		 */
		private final String code;

		/**
		 * Constructor for ConsoleColors.
		 * 
		 * @param code the style code
		 */
		ConsoleColors(String code) {
			this.code = code;
		}

		@Override
		public String toString() {
			return code;
		}
	}
}
