package com.secq.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.secq.app.data.AppEntry
import com.secq.app.databinding.ItemAppBinding

class AppListAdapter(
    private val isLocked: (String) -> Boolean,
    private val onToggle: (AppEntry, Boolean) -> Unit,
) : ListAdapter<AppEntry, AppListAdapter.Holder>(Diff) {

    class Holder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = getItem(position)
        with(holder.binding) {
            icon.setImageDrawable(app.icon)
            label.text = app.label
            lockSwitch.setOnCheckedChangeListener(null)
            lockSwitch.isChecked = isLocked(app.packageName)
            lockSwitch.contentDescription = app.label
            lockSwitch.setOnCheckedChangeListener { _, checked -> onToggle(app, checked) }
            root.setOnClickListener { lockSwitch.toggle() }
        }
    }

    private object Diff : DiffUtil.ItemCallback<AppEntry>() {
        override fun areItemsTheSame(a: AppEntry, b: AppEntry) = a.packageName == b.packageName
        override fun areContentsTheSame(a: AppEntry, b: AppEntry) = a.packageName == b.packageName && a.label == b.label
    }
}
