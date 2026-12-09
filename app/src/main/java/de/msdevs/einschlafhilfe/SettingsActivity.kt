package de.msdevs.einschlafhilfe

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.RelativeLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.msdevs.einschlafhilfe.databinding.ActivitySettingsBinding
import de.msdevs.einschlafhilfe.dialog.AnonymousStatisticsDialog
import androidx.core.net.toUri
import de.msdevs.einschlafhilfe.utils.CustomTab
import de.msdevs.einschlafhilfe.utils.EdgeToEdgeHelper
import android.content.ClipData
import android.util.Log
import android.widget.Toast
import com.google.android.play.core.review.ReviewManagerFactory

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    /*
       Copyright 2017 - 2026 by Marvin Stelter
     */

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        setupStatusBarForAndroid()

        binding.toolbar.setNavigationOnClickListener { finish() }



        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences_settings, rootKey)

            val providerPref = findPreference<Preference>("streaming_provider")
            providerPref?.summary = currentProviderLabel()
            providerPref?.setOnPreferenceClickListener {
                showProviderDialog(providerPref)
                true
            }

            findPreference<Preference>("licenses")?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), AboutLibrariesActivity::class.java))
                true
            }

            findPreference<Preference>("contact")?.setOnPreferenceClickListener {
                openMail()
                true
            }

            findPreference<Preference>("privacy")?.setOnPreferenceClickListener {
                CustomTab().openCustomTab(
                    requireActivity(),
                    "https://citroncode.com/index.php?app=ddf-einschlafhilfe&privacy=1"
                )
                true
            }

            findPreference<Preference>("pref_rate_app")?.setOnPreferenceClickListener {
                launchReview()
                true
            }

            findPreference<Preference>("pref_suggest_idea")?.setOnPreferenceClickListener {
                CustomTab().openCustomTab(
                    requireActivity(),
                    "https://citroncode.com/feedback.php?app=7&type=1&lang=de"
                )
                true
            }

            findPreference<Preference>("pref_report_bug")?.setOnPreferenceClickListener {
                CustomTab().openCustomTab(
                    requireActivity(),
                    "https://citroncode.com/feedback.php?app=7&type=0&lang=de"
                )
                true
            }

            findPreference<Preference>("anonymous_statistics")?.setOnPreferenceClickListener {
                AnonymousStatisticsDialog.show(requireContext())
                true
            }

            findPreference<Preference>("datasource")?.setOnPreferenceClickListener {
                CustomTab().openCustomTab(
                    requireActivity(),
                    "https://creativecommons.org/licenses/by/4.0/legalcode.de"
                )
                true
            }
            findPreference<Preference>(EdgeToEdgeHelper.PREF_IGNORE_CUTOUT)?.setOnPreferenceChangeListener { _, _ ->
                // Wert wird erst nach diesem Listener gespeichert -> Layout einen Moment später neu berechnen
                view?.post { activity?.window?.decorView?.let { ViewCompat.requestApplyInsets(it) } }
                true
            }
        }

        private fun currentProviderLabel(): String {
            val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
            val value = prefs.getString("streaming_provider", "ask") ?: "ask"
            val entries = resources.getStringArray(R.array.streaming_provider_entries)
            val values = resources.getStringArray(R.array.streaming_provider_values)
            val idx = values.indexOf(value).coerceAtLeast(0)
            return entries[idx]
        }

        private fun showProviderDialog(pref: Preference) {
            val entries = resources.getStringArray(R.array.streaming_provider_entries)
            val values = resources.getStringArray(R.array.streaming_provider_values)
            val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
            val current = prefs.getString("streaming_provider", "ask") ?: "ask"
            val checked = values.indexOf(current).coerceAtLeast(0)

            MaterialAlertDialogBuilder(requireContext(), R.style.MyAlertDialogTheme)
                .setTitle(R.string.pref_streaming_provider_title)
                .setSingleChoiceItems(entries, checked) { dialog, which ->
                    prefs.edit().putString("streaming_provider", values[which]).apply()
                    pref.summary = entries[which]
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        private fun openMail() {
            val adresse = "contact@citroncode.com"
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = "mailto:".toUri()
                putExtra(Intent.EXTRA_EMAIL, arrayOf(adresse))
                putExtra(Intent.EXTRA_SUBJECT, "Kontaktanfrage: DDF Folgenauswahl")
                putExtra(Intent.EXTRA_TEXT, "Deine Nachricht hier...")
            }
            try {
                startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                // Keine Mail-App -> Adresse kopieren, damit man sie woanders nutzen kann
                val clipboard = requireContext().getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText("E-Mail", adresse))
                Toast.makeText(requireContext(), R.string.no_mail_app, Toast.LENGTH_LONG).show()
            }
        }
        private fun launchReview() {
            try {
                val manager = ReviewManagerFactory.create(requireContext())
                manager.requestReviewFlow().addOnCompleteListener { request ->
                    if (request.isSuccessful) {
                        val reviewInfo = request.result
                        manager.launchReviewFlow(requireActivity(), reviewInfo)
                            .addOnFailureListener { e ->
                                Log.e("SettingsFragment", "In-app review request failed, reason=$e")
                            }
                            .addOnCompleteListener {
                                Toast.makeText(requireContext(),R.string.review_thanks_message,Toast.LENGTH_SHORT).show()
                            }
                    } else {
                        Log.e("SettingsFragment", "In-app review request failed, reason=${request.exception}")
                    }
                }
            } catch (e: Exception) {
                Log.e("SettingsFragment", "Error: $e")
            }
        }

    }

    private fun setupStatusBarForAndroid() {
        val parentView = findViewById<RelativeLayout>(R.id.rl_settings)
        EdgeToEdgeHelper.applyToolbarScreen(
            root = parentView,
            placeholder = parentView.findViewById(R.id.android15statusBarPlaceHolder_settings),
            toolbar = binding.toolbar,
            content = binding.settingsContainer
        )
    }
}