package com.araeghazaei.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.araeghazaei.app.databinding.ItemJudgmentBinding

class JudgmentAdapter(
    private val onClick: (Judgment) -> Unit,
    private val onFavorite: (Judgment) -> Unit
) : ListAdapter<Judgment, JudgmentAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemJudgmentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(private val b: ItemJudgmentBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(j: Judgment) = with(b) {
            categoryChip.text = "${Categories.iconOf(j.category)}  ${j.category}"
            categoryChip.backgroundTintList =
                android.content.res.ColorStateList.valueOf(Categories.colorOf(j.category))
            categoryChip.setTextColor(0xFFFFFFFF.toInt())
            caseNumber.text = j.caseNumber
            subject.text = j.subject.ifBlank { "—" }
            summary.text = j.summary
            court.text = j.court
            articles.text = if (j.articles.isBlank()) "" else "مواد: ${j.articles}"
            articles.visibility = if (j.articles.isBlank()) android.view.View.GONE
            else android.view.View.VISIBLE
            favIcon.setImageResource(
                if (j.isFavorite) R.drawable.ic_star_on else R.drawable.ic_star_off
            )
            favIcon.contentDescription =
                if (j.isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها"
            favIcon.setOnClickListener { onFavorite(j) }
            root.setOnClickListener { onClick(j) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Judgment>() {
            override fun areItemsTheSame(a: Judgment, b: Judgment) = a.id == b.id
            override fun areContentsTheSame(a: Judgment, b: Judgment) = a == b
        }
    }
}
