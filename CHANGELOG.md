# Changelog

All notable project revisions are listed here in reverse chronological order.

## Unreleased

### Changes that affect results:
- ODE: convergence is based on the rate of change of the current state, `|dy/dt|<a` with accuracy `a` (see `--accuracy`), instead of the average over the last step. Trajectories are unchanged but may stop slightly earlier or later, in particular for oscillating dynamics.
- ODE: more robust step size control and more systematic convergence of best-response dynamics.
- Mutations of continuous traits (Gaussian and range) are reflected at the boundaries of the trait interval instead of redrawn or truncated, which depleted or accumulated traits at the boundaries. Modules with continuous traits default to temperature mutations.
- Continuous traits: cost and benefit functions combine a shape (linear, quadratic, square root, log, exponential, cubic, quartic or power) with an argument (own trait, sum, cross terms or opponent's trait). Some keys changed: costs `12`, `13` are now `15`, `16`; benefits `0`-`4` are now `30`-`34` and `30`-`32` are now `0`, `1`, `5`.
- `--rewire <p>` follows Watts & Strogatz (1998), where the number of links is preserved but not the degrees of nodes. Use `--rewire <p>f` to preserve degrees; `p` is now the fraction of original links that are replaced.
- Scale-free networks `p<e[,k]>` specify the exponent `e` of the power-law and the minimum degree `k`. Klemm-Eguiluz networks no longer contain duplicate links or apply the rewiring probability twice.
- Fixed rewiring of undirected networks, which left one-sided links behind, and random regular graphs, which occasionally were not regular.

### New features:
- New module `eMoran` for the ecological Moran process with vacant sites, contributed by George Berry (#7), including the initialization type `number <n1,...,nd>` for the number of individuals of each trait.
- `--maxinvest` limits the sum of all traits in modules with multiple continuous traits.
- `--precision` sets the precision for recording trajectories and time series; `0` keeps all data points.
- `--rewire` and `--addwire` apply to PDE models as well.

### Bugfixes:
- `--restore` on the command line works again. The option was ignored since `v2.2.0`.
- Saved states resume exactly where they left off:
  - IBS: refresh scores in well-mixed populations, preserve the order of links in random and rewired networks as well as the order of individuals in populations with vacant sites.
  - ODE: store the adaptive step size (`DtTry`).
  - PDE: store the size of the last step (`DtTaken`) if the time increment does not divide the reporting interval.
  - ODE, SDE and PDE: restore states of modules without payoffs (e.g. `SIR`, `LV`).
  - States that had already converged no longer advance after restoring.
- Statistics generate a new structure for each sample if networks are rewired.

### Tests:
- Added unit tests for geometries as well as for saving and resuming runs.

### GUI changes:
- Restoring a state displays "Restoring... please wait." followed by a brief confirmation, which points out states that have already converged.
- View names in `--view` accept abbreviations and extensions using the same first-best-match rules as command-line keys; numeric indices remain available.
- Escape handling is centralized: it aborts running network layouts before performing its other actions, including in popup labs.
- The non-animated layout overlay shows the remaining time and a progress bar with the relaxed-node count. The bar remains indeterminate until a completed sweep is available, and its width stays fixed as the count changes. Once done, the overlay briefly reports whether the layout completed, timed out or was aborted.
- Network layouts can be aborted with a left mouse click on the graph outside the overlay box while the browser window is active. Nodes keep their current positions, the overlay shows "Layout aborted (resume with Shake S)" (styled like the context menu entry) and the console logs "layout aborted: ...".
- Clicking a toolbar or settings button also stops an active network layout, retaining the current positions and reporting the abort in the overlay unless the action replaces the graph.
- Added view options for the 2D and 3D structure views: `+animate` (or just `animate`) and `-animate` force or suppress the animation of the network layout (regardless of network size) and `timeout=<s>` sets the layout time-out in seconds, e.g. `--view "Traits - 2D -animate,timeout=30"`. Like other keys they can be abbreviated, the first best match wins.
- Added the layout schemes *Compact* (default, spreads nodes evenly) and *Structure* (emphasizes clusters, loops and shortcuts) for 2D and 3D networks, available in the new *Network* submenu of the context menu and as view options `compact` and `structure`, e.g. `--view "Traits - 2D structure"`. The submenu also includes *Shake* and *Animate layout*.
- The *View* submenu of the context menu replaces *Zoom* and includes *Reset view* as well as the projections of 3D views.
- Views in 3D can be shifted by dragging with the Shift-key pressed or with two fingers; a single finger rotates the view. The maximum zoom is doubled.
- Added a reusable, non-interactive `ProgressBar` widget in `org.evoludo.ui`, with an optional label and configurable sizing samples.
- Added a feedback `Overlay` (`org.evoludo.ui`) that floats, centered, over a graph in a tooltip-style box and accepts additional widgets, together with `AbstractGraph.showOverlay(...)`, `updateOverlay(...)` and `hideOverlay()`. The box absorbs pointer events; outside it, the graph and its context menu remain accessible, though tooltips, double clicks/taps and node dragging are disabled while it is showing. Also fixed 3D graphs skipping widgets when moving them into the rendering panel.
- Improved 2D and 3D network layouts: better initialization and damping, Barnes-Hut repulsion for large networks, and graph-agnostic convergence checks. Layouts finish when node movement and residual forces remain small, when the sampled shape is stable regardless of rotation, or when link lengths and sampled extent remain stable across two intervals while motion and forces stay bounded. Animated updates show complete sweeps; the default timeout scales with network size (20 seconds at 1,000 nodes).
- During layout, the status line shows the number of fast nodes (moving more than half a node diameter per sweep) and the remaining time; final force and movement diagnostics are logged on completion or timeout.
- Scale 3D network link thickness with the average displayed node diameter, capped to prevent overly thick links.

## [`v2.2.5`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.5) (2026-06-09) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

### Bugfixes:
- Fixed fatal internal EvoLudo errors caused by reloading cached JavaScript code and improve JavaScript error reporting (`f225bb378`).

## [`v2.2.4`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.4) (2026-05-29) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

### Bugfixes:
- Fixed consistency checks, random interaction score handling, prevent duplicate geometry warnings, fix trait-colors for new traits, preserve delay settings (`9ed244b90`, `fd87abca5`, `283ebe618`, `f7de496a0`, `d17fd03fa`).
- Corrected TBT trait names on second-neighbour geometries and tightened constant references in TBT subclasses (`d4a85b367`, `b539e0eb4`).
- Hardened utility and math edge cases in `RingBuffer`, `Functions.roundUp/roundDown`, `Segment2D`, `XMLCoder`, `PlistParser.parseReal`, `CLOParser`, and `MersenneTwister.stateEquals` (`93b673793`, `60316941d`, `1f23079dd`, `44b9ef812`, `9377503de`, `975814d0e`, `a8ad0ae5e`).

### GUI changes:
- Fixed multiple-histogram rendering and histogram graph coordination (`993b72900`).
- Improved EPUB tooltip behavior and custom tooltip coloring (`a7e1f8401`, `7861a8744`).

### Tooling changes:
- Updated script handling for build, fetch, publish, push, and test generation workflows (`112884eb9`).
- Select newest JAR/GWT artifacts, require confirmation for dirty or post-tag HEAD states (`5534f6f2e`).

## [`v2.2.3`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.3) (2026-05-04) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

### Bugfixes:
- Hardened geometry and model initialization, clearing fixed geometries on init, improving hierarchical-geometry parsing, skipping unnecessary well-mixed relaxation, and tightening IBS update/time/payoff consistency (`7808b1eda`, `8d020e2f3`, `aff897150`, `8d55ab8f9`, `672f38f06`).
- Honor disabled traits (`fd69f9de9`).

### Backend changes:
- Streamlined model and competition internals, consistency checks, and competition logic (`c31a73995`, `122746cae`, `31550c653`).
- Improved chunked relaxation and headless simulation behavior (`3c7e9f178`, `1f4e116be`).

### GUI changes:
- Fixed network visualization issues including directed link arrows, link width/zooming, dynamic 3D links, and partial undirected links (`7d6acf9b7`, `d30b86943`, `01501a1cf`, `e53269504`).
- Reworked 2D/3D network layout and link generation, including Fibonacci initialization, more efficient link meshes, reciprocal-link handling, and the new `Link3D` implementation (`32bd07c0f`, `49c507e4e`, `03e3f13c3`, `1c687554d`, `858e72da8`, `4781c0b46`, `7741065ab`, `a75bcf791`).
- Improved graph rendering and interaction robustness with fixes for `PopGraph2D` resizing/drawing (`cd2ae1b19`), line-graph time reversal and data filtering (`88381328a`, `8ead54424`, `cf1b23738`, `bbebf01eb`), histogram end-bin marking (`ba152146b`), legend rendering (`b56699b31`), and `ParaGraph` y-axis label jitter (`0bf023362`).
- Expanded keyboard and context-menu support, including active-view cycling, shortcut advertising, menu key handling, and context-menu item refinements (`79c84ffeb`, `8f6aa1934`, `1efb87aae`, `1e6544e0a`).
- Improved paste handling for settings, graph message handling, y-axis label positioning, and 3D continuous-trait color alignment (`a54fd3af9`, `3c9937d7e`, `c9af23cfd`, `b7887079a`).
- Updated trait colors with a warmer yellow palette (`08614b83f`).

### Tests and release tooling:
- Updated CDL reference tests (`685338599`).
- Improved git-export tag handling and recorded publish-log updates (`40310e9ba`, `c20475a41`).
- Continued Javadoc and JSON maintenance (`4222f0d18`, `9508dfa8b`).

## [`v2.2.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.2) (2026-03-15) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

- Added the `Mutual` module to the public module registry (`e3d4783cb`).
- Recorded the `v2.2.1` publish log update (`7dc4f63d1`).

## [`v2.2.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.1) (2026-03-14) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

### Bugfixes:
- Improved geometry and network robustness with safer allocation/clearing (`b4de6af03`), fixes for random/network geometry memory handling (`63395a3c7`), and corrected Barabasi-Albert connectivity handling (`92c3ed958`).
- Hardened statistics and run-mode handling by preserving model state on apply (`caf9cc8fe`), stopping runs on mode changes (`1102c1c2a`), reporting failed samples immediately (`0d71bc142`), and fixing running-statistics edge cases (`fee01150f`).

### Backend changes:
- Refined model and engine behavior by delegating default model creation to the engine (`03c70227c`), adding `SDEN` to model creation (`72fa74cc4`), and fixing custom-model setup and related semantics (`14be5f0c8`).
- Extended geometry semantics with geometry similarity/equality helpers (`12cf34d80`) and layout triggering only on geometry changes (`a96f4241f`).
- Continued backend model work by publishing the `Mutualism` module (`524f0a29b`) and tightening related model behavior (`9b78bdaec`).

### GUI changes:
- Made view activation and reset behavior more robust by improving 3D loading (`0545e4c3d`), deactivating the active view during GUI reconfiguration (`f31e70da0`), and cancelling layouting on reset (`3c880dd1e`).
- Improved browser responsiveness and user feedback during long operations by adding busy/fatal overlays (`5fa7706ae`, `534dae8aa`), reworking chunked scheduling (`0236769b0`), and refining progress reporting (`2ce763bba`).
- Expanded and polished graph/view controls with legends and positioning options (`968cdced0`, `93e8e9202`), improved context menus (`6a124fe37`), histogram/distribution refinements (`de3a25728`), and better y-axis label placement (`e57bf4668`).

## [`v2.2.0`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.2.0) (2026-02-18) Public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

- Upgraded GWT to `2.13` (`bd73624fa`), added Maven repo packaging (`922d7f5e9`), and improved publish scripting (`cb6f86bd1`).
- Fixed the delay default (`33fd9b6bf`), refreshed README docs (`f75725aea`), and added missing copyright headers (`4cef9bdf8`).
- Refined hierarchy/geometry integration (`2f405ce22`), consolidated lattice-dimension checks (`a2ab958fc`), and fixed second-neighbour boundary handling (`feff5aa95`).
- Streamlined GWT view-update throttling (`882d422a8`), improved histogram vertical sizing (`23f6722ee`), and fixed S3 initial-state handling (`0d33005ba`).
- Improved graph GUI controls: added `ParaGraph` zoom/shift interactions (`b5c6d19c3`) and enabled y-axis label placement to switch between left and right (`2457cda37`).
- Streamlined the context menu, including dedicated zoom and axis submenus (`7d972a36a`, `522f7e77e`).
- Refactored `EvoLudoWeb` view control (`cbe84221a`), extracted `CLOController` (`ffecb236b`), and extracted `RunController` (`323577b11`).
- Introduced major geometry architecture updates: new geometry package/class rollout (`a38ec4120`), hierarchical-geometry rework (`1935d000d`), and geom-package cleanup/renaming (`9888198b5`).
- Expanded multi-species ecological updates in `LV` (`3ab27e2ee`), added DE cross-species competition (`bf1dfc476`), and improved `ParaGraph` autoscaling/clamping for `LV` (`3408de599`).
- Hardened module/model load-unload and CLO handling: model load flow updates (`e284ea4b6`), provider-aware model (un)load (`412d982cf`), and stricter CLO parser behavior (`1de37827f`).

## [`v2.1.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.1.1) (2025-07-28)

- Added a null-safety guard for `activeModel` (`3fb712564`) and updated README documentation links (`065c6bcfe`).

## [`v2.1.0`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.1.0) (2025-07-28)

- Added the `LV` module (`cea81d7c4`), fixed SDE behavior for multi-species/frequency dynamics (`9df4761d2`), and added dual DE dynamics support (`3a0b86c01`).
- Improved realtime increment handling (`c4dd004bc`), refreshed tests for realtime changes (`e624941e7`), and fixed SDE statistics reporting (`d7699fb80`).
- Refactored model interfaces around DE/payoff semantics: `Scores` to `Payoffs` rename (`d74f7805f`), `HasDE` API tightening (`612da3497`), and DE-dependent/multispecies abstraction changes (`9b3591ab8`).
- Continued SIR/ecological model improvements: SIR module introduction (`2270e4e71`), improved optional transition defaults (`ff0c14868`), and follow-up SIR cleanup (`b8f49d343`).

## [`v2.0.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.0.2) (2025-03-09)

- Consolidated javadoc work (`773bd0e28`), added DOI/badge updates in README (`bf58ecec8`), and improved test generation scripting (`850099971`).

## [`v2.0.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.0.1) (2025-01-31)

- Fixed javadoc issues (`b03cf4874`), ensured IBS memory allocation in `check()` (`5f6e8fa93`), adjusted listener ordering (`0b4df073d`), and improved statistics checks (`9ac55a3b9`).

## [`v2.0.0`](https://github.com/evoludolab/EvoLudo/releases/tag/v2.0.0) (2025-01-03) Initial public release: [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.14591549.svg)](https://zenodo.org/doi/10.5281/zenodo.14591549)

- Removed unnecessary population load/unload churn (`c45b71449`), fixed CLO-related testing issues (`59d3a0de3`), added GWT `--help` support (`59ee1de90`), and updated continuous-mutation naming (`e9dfaedb4`).

## [`v1.4.11`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.11) (2024-12-29)

- Test/script refresh with stricter parsing alignment and PDE initialization/disturbance fixes.

## [`v1.4.10`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.10) (2024-12-20)

- Reworked statistics and milestone/listener flow across JRE/GWT, plus substantial test updates.

## [`v1.4.9`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.9) (2024-11-18)

- Revisited 3D animation and graph allocation/initialization for more robust rendering and startup behaviour.

## [`v1.4.8`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.8) (2024-08-12)

- Added distribution-building validation checks.

## [`v1.4.7`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.7) (2024-08-12)

- Standardized CLO naming (`--mutation`, `--init`) and aligned tests with parser/species-update refactors.

## [`v1.4.6`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.6) (2024-08-04)

- Fix for `--run` behaviour and help/GUI sizing edge cases.

## [`v1.4.5`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.5) (2024-08-03)

- Continued JRE modernization (`febd72d25`), improved `simulation()` CLO parsing in JRE (`53b662127`), and revised mutant-related CLO parameters (`55a2bd502`).
- Documented cross-architecture Java numeric differences in `Math` (`bbfb96452`), clarifying Intel vs Apple Silicon test-reference mismatches.

## [`v1.4.4`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.4) (2024-07-29)

- Fixed mutation-related issues and moved fullscreen handling into GWT/web-specific code.

## [`v1.4.3`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.3) (2024-07-27)

- Corrected neighbour sampling, memory allocation in `check()`, and CG option handling.

## [`v1.4.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.2) (2024-07-21)

- Improved model-switch robustness for incompatible parameters and ensured CLO re-parse when needed.

## [`v1.4.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4.1) (2024-06-01)

- Reduced javadoc warnings and fixed aggregate doc generation issues.

## [`v1.4`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.4) (2024-05-21)

- Resolved public/private scenario handling (`a5aa2f801`), polished publishing flow (`0f25d8a88`), and automated git-export publishing steps (`46da8bd3f`).
- Reworked graph/view infrastructure: generic graph class work (`5ce437fb7`), tooltip/controller refactors (`83158676d`), and controller/interface cleanup (`f1937e2b3`).
- Added stationary distributions for discrete modules (`f148ca663`), improved tooltips in multi-species modules (`db5e574d3`), and fixed mean-graph rendering behavior (`18bdc4daa`).

## [`v1.3.12`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.12) (2024-04-04)

- Simplified mutation pipelines, especially for continuous traits.

## [`v1.3.11`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.11) (2024-03-21)

- Improved snapshot triggering and histogram/sourcemap behaviour.

## [`v1.3.10`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.10) (2024-03-20)

- Retired stale IBSD init state fields and fixed statistics/sourcemap regressions.

## [`v1.3.9`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.9) (2024-02-19)

- Added second-neighbour geometry support and associated test/export updates.

## [`v1.3.8`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.8) (2024-02-10)

- Fixed geometry rewiring and improved IBSD parsing and test diagnostics.

## [`v1.3.7`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.7) (2024-01-26)

- Added proportional DE updates and clearer handling of imitation variants.

## [`v1.3.6`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.6) (2024-01-23)

- Fixed focal-player selection and addressed CLO parsing/accounting regressions.

## [`v1.3.5`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.5) (2024-01-15)

- Improved testing paths/scripts and multi-species help behaviour.

## [`v1.3.4`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.4) (2023-12-28)

- Fixed drag-and-drop parsing and plist double-encoding edge cases (`4ea192ea9`).
- Corrected plist double encoding for negative values by switching to long-bit based handling (`6d2b787c9`).

## [`v1.3.3`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.3) (2023-12-20)

- Improved argument splitting/parsing and mutation-range handling.

## [`v1.3.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.2) (2023-12-09)

- Script/link/test-generation cleanup and score-reset API simplification.

## [`v1.3.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.1) (2023-11-22)

- Introduced breaking CLO option updates with static-module and launcher fixes.

## [`v1.3.0`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.3.0) (2023-11-11)

- Build/version metadata refresh with README and script modernization.

## [`v1.2.5`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2.5) (2023-10-27)

- Added statistics sample-count option and improved JRE simulation flow.

## [`v1.2.4`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2.4) (2023-10-25)

- Build extension cleanup plus CLO/help/reference-test maintenance.

## [`v1.2.3`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2.3) (2023-10-22)

- Fixed failing tests and made reversed-time ODE/SDE trajectory handling more robust.

## [`v1.2.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2.2) (2023-10-15)

- Improved trait-name parsing and continuous colour-map handling.

## [`v1.2.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2.1) (2023-10-04)

- Patched PDE race conditions and tightened convergence/test behaviour.

## [`v1.2`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.2) (2023-08-01)

- Fixed RSP color handling (`94e996ba2`) and improved lattice-node shifting in `PopGraph2D` (`f45f2d336`).
- Added point markers (`0b81c6b84`), introduced line-graph zoom/shift controls (`f032646a1`), and fixed pinch-zoom behavior in `PopGraph2D` (`206f8eb71`).

## [`v1.1`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.1) (2021-04-30)

- Fixed multi-species loading (`fc47d8aef`), followed by broader cleanup (`df057f89e`) and IBS CLO-provider unload hardening (`82bbc9669`).
- Fixed geometry-name encoding (`cfe1e115e`) and improved plist difference reporting (`96219abc6`).

## `pde-tracers` (2020-06-10)

- Retiring PDE tracers.

## [`v1.0`](https://github.com/evoludolab/EvoLudo/releases/tag/v1.0) (2019-10-16)

- Initial git commit, migrated from `svn`.

## `java3d-expiring` (2019-10-13)

- Last revision with Java3D support.
