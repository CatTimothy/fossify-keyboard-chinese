package org.fossify.keyboard.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGoneIf
import org.fossify.keyboard.R

/** A row of [LearnedDataAdapter]: a section title, or something learned that can be deleted. */
sealed class LearnedItem {
    data class Header(val title: String) : LearnedItem()
    class Entry(val text: String, val detail: String, val delete: () -> Unit) : LearnedItem()
}

class LearnedDataAdapter(
    private val textColor: Int,
    private val accentColor: Int,
    private val onDelete: (LearnedItem.Entry) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var items: List<LearnedItem> = emptyList()
        set(value) {
            field = value
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view)

    override fun getItemViewType(position: Int) = if (items[position] is LearnedItem.Header) HEADER else ENTRY

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val layout = if (viewType == HEADER) R.layout.item_learned_header else R.layout.item_learned_entry
        return ViewHolder(LayoutInflater.from(parent.context).inflate(layout, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val view = holder.itemView
        when (val item = items[position]) {
            is LearnedItem.Header -> (view as TextView).apply {
                text = item.title
                setTextColor(accentColor)
            }

            is LearnedItem.Entry -> {
                view.findViewById<TextView>(R.id.learned_entry_text).apply {
                    text = item.text
                    setTextColor(textColor)
                }
                view.findViewById<TextView>(R.id.learned_entry_detail).apply {
                    text = item.detail
                    setTextColor(textColor)
                    beGoneIf(item.detail.isEmpty())
                }
                view.findViewById<ImageView>(R.id.learned_entry_delete).apply {
                    applyColorFilter(textColor)
                    setOnClickListener { onDelete(item) }
                }
            }
        }
    }

    override fun getItemCount() = items.size

    private companion object {
        const val HEADER = 0
        const val ENTRY = 1
    }
}
