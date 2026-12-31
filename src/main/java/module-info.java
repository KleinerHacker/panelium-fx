/*
 * Copyright (c) KleinerHacker alias Pfeiffer C Soft 2026-2027.
 * This work is licensed under the Apache License, Version 2.0.
 * You may not use this file except in compliance with the License.
 * You may obtain a copy of the License at:
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, this software is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations.
 */

/**
 * Panelium FX - JavaFX chrome (window decoration) and ribbon-style menu pane components.
 */
module org.pcsoft.framework.panelium.fx {
    // The public API is built on JavaFX and Kotlin types, so consumers read both transitively.
    requires transitive javafx.controls;
    requires transitive javafx.fxml;
    requires transitive kotlin.stdlib;

    // MVVM wiring is an implementation detail and never part of the public API.
    requires de.saxsys.mvvmfx;

    exports org.pcsoft.framework.panelium.chrome;
    exports org.pcsoft.framework.panelium.menupane;

    // FXMLLoader injects the @FXML members, mvvmfx the view models, and both read the FXML and CSS
    // resources that live next to the classes. The 'internal' packages are not exported or opened:
    // the internal resource bundle is only read from inside this module.
    opens org.pcsoft.framework.panelium.chrome to javafx.fxml, de.saxsys.mvvmfx;
    opens org.pcsoft.framework.panelium.menupane to javafx.fxml, de.saxsys.mvvmfx;
}
