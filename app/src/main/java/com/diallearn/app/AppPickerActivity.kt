package com.diallearn.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.diallearn.app.databinding.ActivityAppPickerBinding
import com.diallearn.app.databinding.ItemAppRowBinding

data class InstalledAppItem(
    val name: String,
    val pkg: String,
    val icon: Drawable
)

class AppPickerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAppPickerBinding
    private lateinit var prefs: PrefsManager
    private val selectedPackages = mutableSetOf<String>()
    private val allApps = mutableListOf<InstalledAppItem>()
    private val filteredApps = mutableListOf<InstalledAppItem>()
    private lateinit var adapter: AppListAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        selectedPackages.addAll(prefs.lockedPackages)

        adapter = AppListAdapter(filteredApps, selectedPackages)
        binding.rvApps.layoutManager = LinearLayoutManager(this)
        binding.rvApps.adapter = adapter

        loadLaunchableApps()

        binding.etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterApps(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnDoneApps.setOnClickListener {
            prefs.lockedPackages = selectedPackages.toSet()
            finish()
        }
    }

    private fun loadLaunchableApps() {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val seen = mutableSetOf<String>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString() ?: pkg
            val icon = ri.loadIcon(pm)
            allApps.add(InstalledAppItem(label, pkg, icon))
        }
        allApps.sortWith(
            compareByDescending<InstalledAppItem> { selectedPackages.contains(it.pkg) }
                .thenBy { it.name.lowercase() }
        )
        filteredApps.clear()
        filteredApps.addAll(allApps)
        adapter.notifyDataSetChanged()
    }

    private fun filterApps(query: String) {
        val q = query.trim().lowercase()
        filteredApps.clear()
        if (q.isEmpty()) filteredApps.addAll(allApps)
        else filteredApps.addAll(allApps.filter {
            it.name.lowercase().contains(q) || it.pkg.lowercase().contains(q)
        })
        adapter.notifyDataSetChanged()
    }

    private class AppListAdapter(
        private val items: List<InstalledAppItem>,
        private val selected: MutableSet<String>
    ) : RecyclerView.Adapter<AppListAdapter.VH>() {

        class VH(val b: ItemAppRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            return VH(ItemAppRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.b.ivAppIcon.setImageDrawable(item.icon)
            holder.b.tvAppName.text = item.name
            holder.b.tvAppPkg.text = item.pkg
            holder.b.cbAppSelected.setOnCheckedChangeListener(null)
            holder.b.cbAppSelected.isChecked = selected.contains(item.pkg)

            val toggle = {
                if (selected.contains(item.pkg)) selected.remove(item.pkg) else selected.add(item.pkg)
                holder.b.cbAppSelected.isChecked = selected.contains(item.pkg)
            }
            holder.b.root.setOnClickListener { toggle() }
            holder.b.cbAppSelected.setOnClickListener { toggle() }
        }

        override fun getItemCount(): Int = items.size
    }
}
