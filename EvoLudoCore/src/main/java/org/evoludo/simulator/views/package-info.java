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
 * Views visualize the state of models and let users interact with them.
 * <p>
 * Modules request views by implementing the {@code Has*} interfaces, e.g.
 * {@link HasPop2D} or {@link HasS3}, which keeps modules independent of the
 * graphics of each platform. The views themselves are implemented in the
 * modules {@code EvoLudoGWT}, for the browser, and {@code EvoLudoJRE}, for the
 * desktop, and include time series, histograms, phase planes, simplices, and
 * population structures in two and three dimensions.
 */
package org.evoludo.simulator.views;
