package de.msdevs.einschlafhilfe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.mikepenz.aboutlibraries.ui.compose.LibraryDefaults
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.m3.chipColors
import com.mikepenz.aboutlibraries.ui.compose.m3.libraryColors
import com.mikepenz.aboutlibraries.ui.compose.m3.style.m3VariantColors
import com.mikepenz.aboutlibraries.ui.compose.style.LicenseHueResolver
import com.mikepenz.aboutlibraries.ui.compose.variant.LibrariesDensity
import com.mikepenz.aboutlibraries.ui.compose.variant.LibrariesVariant
import com.mikepenz.aboutlibraries.ui.compose.variant.LibraryActionMode
import de.msdevs.einschlafhilfe.ui.AppThemeNoToolbar

class AboutLibrariesActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val onPrimary = Color(0xFFFFFFFF)

        setContent {
            val primary     = colorResource(R.color.colorPrimary)
            val primaryDark = colorResource(R.color.colorPrimaryDark)
            val background  = colorResource(R.color.black)

            // Nur seitlich einrücken (Kamera / seitliche Navigationsleiste im Querformat)
            val horizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

            AppThemeNoToolbar {
                Scaffold(
                    containerColor = background,
                    topBar = {
                        Column {
                            // Statusbar-Bereich
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .windowInsetsTopHeight(WindowInsets.statusBars)
                                    .background(primaryDark)
                            )
                            TopAppBar(
                                title = { Text(stringResource(R.string.pref_licenses_title)) },
                                navigationIcon = {
                                    IconButton(onClick = { finish() }) {
                                        Icon(
                                            painterResource(R.drawable.ic_back),
                                            contentDescription = null
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = primary,
                                    titleContentColor = onPrimary,
                                    navigationIconContentColor = onPrimary
                                ),
                                // Kein Statusbar-Padding (macht die Box), nur seitlich
                                windowInsets = horizontalInsets
                            )
                        }
                    }
                ) { padding ->
                    val libraries by produceLibraries(R.raw.aboutlibraries)
                    val libs = libraries

                    if (libs == null || libs.libraries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = primary)
                        }
                    } else {
                        LibrariesContainer(
                            libraries = libs,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = padding.calculateTopPadding())
                                .windowInsetsPadding(horizontalInsets),
                            contentPadding = WindowInsets.navigationBars
                                .only(WindowInsetsSides.Bottom)
                                .asPaddingValues(),
                            actionMode = LibraryActionMode.Icons,
                            variant = LibrariesVariant.Refined,
                            density = LibrariesDensity.Cozy,
                            colors = LibraryDefaults.libraryColors(
                                licenseChipColors = LibraryDefaults.chipColors(
                                    containerColor = primary,
                                    contentColor = onPrimary
                                )
                            ),
                            variantColors = LibraryDefaults.m3VariantColors(
                                licenseHueResolver = LicenseHueResolver.None,
                                licenseBadgeContainer = primary,
                                licenseBadgeContent = onPrimary
                            )
                        )
                    }
                }
            }
        }
    }
}