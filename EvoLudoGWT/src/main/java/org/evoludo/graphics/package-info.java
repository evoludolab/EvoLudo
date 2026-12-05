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

/**
 * Graphs for the browser, drawn on HTML canvases or, in three dimensions, with
 * WebGL.
 * <p>
 * {@link AbstractGraph} provides the functionality shared by all graphs, such
 * as frames, axes, zooming, panning and tooltips. Its subclasses show time
 * series, histograms, phase planes, simplices, and population structures in
 * one, two and three dimensions. The 3D graphs build on the Parallax library.
 * The views of {@link org.evoludo.simulator.views} arrange the graphs. The
 * module {@code EvoLudoJRE} provides corresponding graphs for the desktop,
 * based on Swing.
 */
package org.evoludo.graphics;
