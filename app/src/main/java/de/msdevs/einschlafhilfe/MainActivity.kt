package de.msdevs.einschlafhilfe

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.msdevs.einschlafhilfe.adapter.KapitelAdapter
import de.msdevs.einschlafhilfe.adapter.LinkAdapter
import de.msdevs.einschlafhilfe.adapter.SprecherAdapter
import de.msdevs.einschlafhilfe.data.local.Episode
import de.msdevs.einschlafhilfe.domain.EpisodeDetails
import de.msdevs.einschlafhilfe.data.repository.EpisodeRepository
import de.msdevs.einschlafhilfe.data.local.Kategorie
import de.msdevs.einschlafhilfe.databinding.ActivityMainBinding
import de.msdevs.einschlafhilfe.dialog.AnonymousStatisticsDialog
import de.msdevs.einschlafhilfe.utils.AnalyticsTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.graphics.drawable.Drawable
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import de.msdevs.einschlafhilfe.utils.CustomTab
import kotlin.coroutines.cancellation.CancellationException
import com.google.android.material.appbar.AppBarLayout
import de.msdevs.einschlafhilfe.utils.ScreenshotHandler

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var toolbar: Toolbar
    private lateinit var repo: EpisodeRepository

    private var playMenuItem: android.view.MenuItem? = null
    private var currentEpisode: Episode? = null
    private var collapsedTitle: String = ""
    private var playAvailable: Boolean = true
    private var isCollapsed: Boolean = false

    private var headerFullHeight: Int = 0

    // Querformat (res/layout-land) hat kein AppBarLayout -> daran erkennen wir das Layout
    private val isLandscapeLayout get() = binding.appBarLayout == null
    private lateinit var toolbarBg: android.graphics.drawable.ColorDrawable
    private lateinit var statusBg: android.graphics.drawable.ColorDrawable

    private var coverShowsArtwork: Boolean? = null
    private var coverHoehe = 0
    private var nextJob: kotlinx.coroutines.Job? = null
    private val filterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        lifecycleScope.launch {
            if (!repo.isVorratValid()) {
                repo.refillVorrat()
                preloadCovers()
            }
            showCurrent()
        }
    }
    /*
     Copyright 2017 - 2026 by Marvin Stelter
    */

    // Ohne Cover: feste Toolbar, kein Header, nichts klappt ein (wird beim Start festgelegt)
    private var ohneCover = false

    private fun coversLaden(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean(PREF_LOAD_COVERS, true)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ScreenshotHandler.disableScreenshots(this)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = EpisodeRepository(this)

        toolbar = binding.toolbar
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false


        ohneCover = !coversLaden()

        setupCoverInsets()
        setupCollapsingFade()
        setupFabInsets()
        if (ohneCover) setupOhneCover()

        binding.recyclerLinks.layoutManager = LinearLayoutManager(this)

        binding.recyclerKapitel.layoutManager = LinearLayoutManager(this)
        binding.recyclerSprecher.layoutManager = LinearLayoutManager(this)

        binding.fabFilter.setOnClickListener {
            filterLauncher.launch(Intent(this, FilterActivity::class.java))
        }
        binding.fabReload.setOnClickListener {
            if (nextJob?.isActive == true) return@setOnClickListener
            nextJob = lifecycleScope.launch {
                val next = repo.next()
                preloadCovers()
                if (next != null) bind(next)
            }
        }

        binding.buttonPlayHeader.setOnClickListener { onPlayClicked() }

        startupFlow()

        AnonymousStatisticsDialog.showIfNeeded(this)
        if (savedInstanceState == null && AnonymousStatisticsDialog.isEnabled(this)) {
            sendAnalyticsCall()
        }
    }

    // ---------- Daten-Flow ----------

    private fun startupFlow() {
        lifecycleScope.launch {
            val hasCurrent = repo.current() != null

            if (hasCurrent) {
                showCurrent()
            } else {
                setLoading(true)
            }

            var offline = false
            if (repo.needsSync()) {
                try {
                    repo.sync()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Kein Netz: mit den gespeicherten Daten weitermachen, falls vorhanden
                    offline = true
                }
            }

            if (!repo.isVorratValid()) {
                repo.refillVorrat()
                preloadCovers()
            }

            val ep = repo.current()
            setLoading(false)

            if (ep == null) {
                // Nichts gespeichert und kein Netz -> erst jetzt den Dialog zeigen
                if (offline) showNoInternet()
                return@launch
            }
            if (ep.id != currentEpisode?.id) bind(ep)
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.progressInitial.visibility =
            if (loading) View.VISIBLE else View.GONE
        val contentVis = if (loading)View.INVISIBLE else View.VISIBLE
        binding.appBarLayout?.visibility = contentVis
        // Ohne Cover bleibt das Bild ausgeblendet (sonst taucht es im Querformat nach dem Laden wieder auf)
        if (isLandscapeLayout && !ohneCover) binding.coverImage.visibility = contentVis
        binding.nestedScrollView.visibility = contentVis
    }

    private suspend fun showCurrent() {
        val ep = repo.current() ?: return
        if (ep.id != currentEpisode?.id) bind(ep)
    }

    private suspend fun preloadCovers() {
        if (ohneCover) return   // Cover aus -> nichts vorladen
        val urls = repo.vorratCoverUrls(useArtwork())
        withContext(Dispatchers.Main) {
            urls.forEach { Glide.with(this@MainActivity).load(it).preload() }
        }
    }

    /**
     * Kein Netz und keine gespeicherten Folgen: Nur der schwarze Hintergrund bleibt sichtbar,
     * der Dialog lässt sich nicht wegklicken – entweder erneut versuchen oder App schließen.
     */
    private fun showNoInternet() {
        // Alles ausblenden, nur der schwarze Root-Hintergrund bleibt
        val root = binding.root as ViewGroup
        for (i in 0 until root.childCount) root.getChildAt(i).visibility = View.GONE

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.no_internet_title))
            .setMessage(getString(R.string.no_internet_message))
            .setCancelable(false)
            .setPositiveButton(getString(R.string.dialog_retry)) { _, _ ->
                // Activity sauber neu aufbauen -> startet den Ladevorgang von vorn
                recreate()
            }
            .setNegativeButton(getString(R.string.dialog_close_app)) { _, _ ->
                finishAffinity()
            }
            .show()
    }

    private fun bind(ep: Episode) {
        currentEpisode = ep

        // DR3i gibt es nicht mehr im Streaming -> kein Play
        playAvailable = ep.kategorie != Kategorie.DR3I
        binding.buttonPlayHeader.visibility =
            if (playAvailable) android.view.View.VISIBLE else android.view.View.GONE
        playMenuItem?.isVisible = playAvailable && isCollapsed

        val nummerText = if (ep.nummer != null) {
            getString(R.string.folge_prefix, ep.nummer)
        } else {
            getString(R.string.kurzgeschichte)
        }
        binding.textNummer.text = nummerText
        binding.textTitel.text = ep.titel
        binding.textAutor.text = ep.autor ?: ""


        val hasBeschreibung = !ep.beschreibung.isNullOrBlank()
        binding.labelBeschreibung.visibility = if (hasBeschreibung) View.VISIBLE else View.GONE
        binding.textBeschreibung.visibility = if (hasBeschreibung) View.VISIBLE else View.GONE
        binding.textBeschreibung.text = ep.beschreibung ?: ""

        collapsedTitle = if (ep.nummer != null) {
            getString(R.string.collapsed_title_format, ep.nummer, ep.titel)
        } else {
            ep.titel
        }
        // Ohne Cover steht der Titel dauerhaft in der Toolbar
        if (ohneCover) toolbar.title = collapsedTitle

        binding.textJahr.text = ep.jahr?.toString() ?: getString(R.string.value_none)
        binding.textDauer.text = getString(R.string.dauer_minuten, ep.dauerMs / 60000)
        binding.textInfoAutor.text = ep.autor ?: getString(R.string.value_none)
        binding.textSkriptautor.text = ep.skriptautor ?: getString(R.string.value_none)

        loadCover(ep)

        val details = EpisodeDetails.parse(ep)
        binding.recyclerKapitel.adapter = KapitelAdapter(details.kapitel ?: emptyList())
        binding.recyclerSprecher.adapter = SprecherAdapter(details.sprechrollen ?: emptyList())


        binding.headerInfo.updateLayoutParams { height = ViewGroup.LayoutParams.WRAP_CONTENT }
        binding.headerInfo.post {
            headerFullHeight = binding.headerInfo.height
            if (isLandscapeLayout) updateLandscapeCollapse(binding.nestedScrollView.scrollY)
        }
        buildLinks(ep)
    }

    private fun buildLinks(ep: Episode) {
        val links = buildList {
            ep.dreifragezeichenUrl?.let { add(getString(R.string.provider_dreifragezeichen) to it) }
            ep.spotifyUrl?.let { add(getString(R.string.provider_spotify) to it) }
            ep.appleMusicUrl?.let { add(getString(R.string.provider_apple_music) to it) }
            ep.amazonMusicUrl?.let { add(getString(R.string.provider_amazon_music) to it) }
            ep.youtubeMusicUrl?.let { add(getString(R.string.provider_youtube_music) to it) }
            ep.deezerUrl?.let { add(getString(R.string.provider_deezer) to it) }
        }
        binding.recyclerLinks.adapter = LinkAdapter(links) { url ->
            if (url == ep.dreifragezeichenUrl) {
                CustomTab().openCustomTab(this, url)
            } else {
                openUrl(url)
            }
        }
    }

    // ---------- Play ----------

    private fun onPlayClicked() {
        val ep = currentEpisode ?: return
        if (ep.kategorie == Kategorie.DR3I) return

        val provider = PreferenceManager
            .getDefaultSharedPreferences(this)
            .getString("streaming_provider", "ask") ?: "ask"

        val url = when (provider) {
            "spotify" -> ep.spotifyUrl
            "applemusic" -> ep.appleMusicUrl
            "amazonmusic" -> ep.amazonMusicUrl
            "youtubemusic" -> ep.youtubeMusicUrl
            "deezer" -> ep.deezerUrl
            else -> null
        }

        if (provider == "ask" || url == null) {
            showProviderChooser(ep)
        } else {
            openUrl(url)
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            // Keine App installiert, die den Link öffnen kann -> kein Absturz
            Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showProviderChooser(ep: Episode) {
        val options = buildList {
            ep.spotifyUrl?.let { add(Triple(getString(R.string.provider_spotify), "spotify", it)) }
            ep.appleMusicUrl?.let { add(Triple(getString(R.string.provider_apple_music), "applemusic", it)) }
            ep.amazonMusicUrl?.let { add(Triple(getString(R.string.provider_amazon_music), "amazonmusic", it)) }
            ep.youtubeMusicUrl?.let { add(Triple(getString(R.string.provider_youtube_music), "youtubemusic", it)) }
            ep.deezerUrl?.let { add(Triple(getString(R.string.provider_deezer), "deezer", it)) }
        }
        if (options.isEmpty()) return

        val labels = options.map { it.first }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.play_with_title))
            .setItems(labels) { _, which ->
                val (_, key, url) = options[which]
                PreferenceManager.getDefaultSharedPreferences(this)
                    .edit()
                    .putString("streaming_provider", key)
                    .apply()
                openUrl(url)
            }
            .show()
    }

    // ---------- Menü ----------

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        playMenuItem = menu.findItem(R.id.action_play)
        playMenuItem?.isVisible = playAvailable && isCollapsed
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId == R.id.action_play) {
            onPlayClicked()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---------- Insets / Collapsing ----------

    // Fenster- statt Bildschirmgröße: wichtig für geteilten Bildschirm, Fenstermodus und Foldables
    private val displayBreite get() = windowManager.currentWindowMetrics.bounds.width()
    private val fensterHoehe get() = windowManager.currentWindowMetrics.bounds.height()

    /** Höhe für quadratische Cover: Fensterbreite, auf Tablets im Hochformat begrenzt (res/values-sw600dp-port). */
    private val coverBasisHoehe: Int
        get() {
            val maxAnteil = resources.getFraction(R.fraction.cover_max_hoehe, 1, 1)
            return minOf(displayBreite, (fensterHoehe * maxAnteil).toInt())
        }

    private fun setupCoverInsets() {
        if (isLandscapeLayout) {
            setupLandscapeInsets()
            return
        }
        // ---- Hochformat: unverändert ----
        val appBarLayout = binding.appBarLayout!!
        coverHoehe = coverBasisHoehe      // vorher: displayBreite
        appBarLayout.updateLayoutParams { height = coverHoehe }      // vorher displayBreite
        binding.coverImage.updateLayoutParams {
            width = displayBreite                                     // Breite bleibt!
            height = coverHoehe                                       // vorher displayBreite
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            binding.statusBarPlaceholder.updateLayoutParams { height = statusBarHeight }
            appBarLayout.updatePadding(top = statusBarHeight)
            // Ohne Cover: AppBar nur so hoch wie Statusleiste + Toolbar
            appBarLayout.updateLayoutParams {
                height = if (ohneCover) statusBarHeight + toolbar.layoutParams.height else coverHoehe
            }
            (binding.coverImage.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = -statusBarHeight
                binding.coverImage.layoutParams = this
            }
            insets
        }
    }

    /** Querformat: Statusbar-Höhe, seitliche Navigationsleiste/Notch, Inhalt unter der Toolbar starten. */
    private fun setupLandscapeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val seiten = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.statusBarPlaceholder.updateLayoutParams { height = statusBarHeight }
            // Links 0: mit Cover geht das Cover bis an den Rand, ohne Cover die Toolbar.
            root.updatePadding(left = 0, right = seiten.right)
            if (ohneCover) {
                // Ohne Cover beginnt der Inhalt links am Rand -> Titel und Inhalt weichen Kamera/Navigationsleiste aus
                toolbar.updatePadding(left = seiten.left)
                binding.nestedScrollView.updatePadding(left = seiten.left)
            }
            // Mit Cover: Inhalt direkt unter der Statusleiste (Toolbar blendet erst beim Scrollen ein).
            // Ohne Cover ist die Toolbar immer da -> Inhalt beginnt darunter.
            binding.nestedScrollView.updatePadding(
                top = statusBarHeight + if (ohneCover) toolbar.layoutParams.height else 0
            )
            insets
        }
    }

    private fun setupCollapsingFade() {
        // Schwarz nur im Querformat MIT Cover. Sonst (Hochformat, Tablet-Hochformat,
        // Querformat ohne Cover) Primärfarbe wie bisher.
        val schwarz = isLandscapeLayout && !ohneCover
        val scrimColor = if (schwarz) android.graphics.Color.BLACK
        else ContextCompat.getColor(this, R.color.colorPrimary)
        val scrimColorDark = if (schwarz) android.graphics.Color.BLACK
        else ContextCompat.getColor(this, R.color.colorPrimaryDark)
        toolbarBg = scrimColor.toDrawable().apply { alpha = 0 }
        toolbar.background = toolbarBg
        statusBg = scrimColorDark.toDrawable().apply { alpha = 0 }
        binding.statusBarPlaceholder.background = statusBg

        if (isLandscapeLayout) {
            // Querformat: Toolbar ist anfangs unsichtbar (und lässt Touches durch),
            // sie blendet erst ein, wenn header_info weggescrollt ist.
            toolbarBg.alpha = 255
            toolbar.alpha = 0f
            toolbar.visibility = View.INVISIBLE
            binding.nestedScrollView.setOnScrollChangeListener(
                NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                    updateLandscapeCollapse(scrollY)
                }
            )
            return
        }

        // ---- Hochformat: unverändert ----
        binding.appBarLayout!!.addOnOffsetChangedListener(
            com.google.android.material.appbar.AppBarLayout.OnOffsetChangedListener { appBar, verticalOffset ->
                if (ohneCover) return@OnOffsetChangedListener   // Ohne Cover klappt nichts ein
                val range = appBar.totalScrollRange
                if (range == 0) return@OnOffsetChangedListener
                val scrolled = -verticalOffset

                val dockStart = range * 0.75f
                val df = ((scrolled - dockStart) / (range - dockStart)).coerceIn(0f, 1f)
                val a = (df * 255).toInt()
                toolbarBg.alpha = a
                statusBg.alpha = a

                val headerStart = range * 0.95f
                val hf = ((scrolled - headerStart) / (range - headerStart)).coerceIn(0f, 1f)
                binding.headerInfo.alpha = 1f - hf
                if (headerFullHeight > 0) {
                    binding.headerInfo.updateLayoutParams {
                        height = (headerFullHeight * (1f - hf)).toInt()
                    }
                }

                isCollapsed = df >= 1f
                toolbar.title = if (isCollapsed) collapsedTitle else ""
                playMenuItem?.isVisible = playAvailable && isCollapsed
            }
        )
    }

    /**
     * Querformat: f = wie weit header_info unter die Statusleiste gescrollt ist
     * (0 = ganz sichtbar, 1 = ganz weg). Der Header blendet über den ganzen Weg aus,
     * die Toolbar (Titel + Play) blendet in der zweiten Hälfte ein und ersetzt ihn.
     */
    private fun updateLandscapeCollapse(scrollY: Int) {
        if (ohneCover) return   // Ohne Cover: Toolbar fest, Header ausgeblendet
        val header = binding.headerInfo
        if (header.height == 0) return
        val start = (binding.contentContainer.top + header.top - binding.nestedScrollView.paddingTop).toFloat()
        val f = ((scrollY - start) / header.height).coerceIn(0f, 1f)
        val tf = ((f - 0.5f) / 0.5f).coerceIn(0f, 1f)

        header.alpha = 1f - f
        statusBg.alpha = (tf * 255).toInt()
        toolbar.alpha = tf
        toolbar.visibility = if (tf > 0f) View.VISIBLE else View.INVISIBLE

        isCollapsed = tf > 0f
        toolbar.title = if (isCollapsed) collapsedTitle else ""
        playMenuItem?.isVisible = playAvailable && isCollapsed
    }

    private fun setupFabInsets() {
        val fabMargin = (10 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.fabReload) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = nav + fabMargin }
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.fabFilter) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = nav + fabMargin + (66 * resources.displayMetrics.density).toInt()
            }
            insets
        }
    }
    private fun sendAnalyticsCall() {
        try {
            AnalyticsTracker.track()
        } catch (e: Exception) {
            Log.e("MainActivity", "Critical error in sendAnalyticsCall: " + e.message)
        }
    }
    private fun useArtwork(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean(PREF_SHOW_ARTWORK, false)

    private fun loadCover(ep: Episode) {
        if (ohneCover) return   // Cover aus -> kein Bild laden
        val artwork = useArtwork()
        coverShowsArtwork = artwork
        val url = if (artwork) ep.artwork ?: ep.coverUrl else ep.coverUrl

        // Nur Artworks im Hochformat bekommen ihre echte Höhe, Cover bleiben quadratisch
        val anpassen = artwork && ep.artwork != null && !isLandscapeLayout
        if (!anpassen) setCoverHoehe(coverBasisHoehe)

        Glide.with(this)
            .load(url)
            .error(Glide.with(this).load(ep.coverUrl))
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(
                    e: GlideException?, model: Any?,
                    target: Target<Drawable>, isFirstResource: Boolean
                ): Boolean {
                    // Artwork nicht ladbar -> Fallback aufs Cover -> wieder quadratisch
                    if (anpassen) setCoverHoehe(coverBasisHoehe)
                    return false
                }

                override fun onResourceReady(
                    resource: Drawable, model: Any, target: Target<Drawable>?,
                    dataSource: DataSource, isFirstResource: Boolean
                ): Boolean {
                    if (anpassen && resource.intrinsicWidth > 0 && resource.intrinsicHeight > 0) {
                        setCoverHoehe(artworkHoehe(resource.intrinsicWidth, resource.intrinsicHeight))
                    }
                    return false
                }
            })
            .into(binding.coverImage)
    }

    /** Höhe passend zum Seitenverhältnis, begrenzt auf 40 % Breite bis 80 % Bildschirmhöhe. */
    private fun artworkHoehe(w: Int, h: Int): Int {
        val hoehe = (displayBreite.toLong() * h / w).toInt()
        val maxAnteil = minOf(0.8f, resources.getFraction(R.fraction.cover_max_hoehe, 1, 1))
        val max = (fensterHoehe * maxAnteil).toInt()
        val min = (displayBreite * 0.4f).toInt().coerceAtMost(max)
        return hoehe.coerceIn(min, max)
    }

    /** Setzt AppBar- und Bildhöhe (nur Hochformat, im Querformat passiert nichts). */
    private fun setCoverHoehe(hoehe: Int) {
        val appBar = binding.appBarLayout ?: return
        if (hoehe == coverHoehe) return
        coverHoehe = hoehe
        appBar.updateLayoutParams { height = hoehe }
        binding.coverImage.updateLayoutParams { height = hoehe }
    }

    /** Ohne Cover: Toolbar dauerhaft sichtbar mit Titel + Play, Header weg, nichts klappt ein. */
    private fun setupOhneCover() {
        binding.coverImage.visibility = View.GONE
        binding.headerInfo.visibility = View.GONE

        toolbarBg.alpha = 255
        statusBg.alpha = 255
        toolbar.alpha = 1f
        toolbar.visibility = View.VISIBLE
        isCollapsed = true   // -> Play-Button im Toolbar-Menü sichtbar

        // Hochformat: AppBar scrollt nicht mehr mit (gibt es im Querformat nicht)
        binding.collapsingToolbar?.let { ct ->
            ct.updateLayoutParams<AppBarLayout.LayoutParams> { scrollFlags = 0 }
            // Alles außer der Toolbar ausblenden (Cover + Verlauf). Der Verlauf ist sonst
            // höher als die Toolbar und dunkelt die Statusleiste ab.
            for (i in 0 until ct.childCount) {
                val child = ct.getChildAt(i)
                if (child !== toolbar) child.visibility = View.GONE
            }
        }
        // Hochformat: Die AppBar liegt (mit Schatten) über dem Statusleisten-Platzhalter
        // und verdeckt ihn -> Statusleisten-Farbe direkt als AppBar-Hintergrund setzen
        binding.appBarLayout?.background =
            ContextCompat.getColor(this, R.color.colorPrimaryDark).toDrawable()
    }

    override fun onResume() {
        super.onResume()
        // Cover-Einstellung geändert? Dann Screen im passenden Modus neu aufbauen.
        // (ohneCover müsste immer das Gegenteil von coversLaden() sein – sind beide gleich, wurde umgeschaltet)
        if (ohneCover == coversLaden()) {
            recreate()
            return
        }
        val ep = currentEpisode ?: return
        if (coverShowsArtwork != useArtwork()) loadCover(ep)
    }

    companion object {
        const val PREF_SHOW_ARTWORK = "show_artwork"
        const val PREF_LOAD_COVERS = "load_covers"
    }
}