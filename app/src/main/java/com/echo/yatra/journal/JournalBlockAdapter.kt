package com.echo.yatra.journal

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.echo.yatra.R

class JournalBlockAdapter(
    private val blocks: MutableList<JournalBlock>,
    private val onImageClick: (Int) -> Unit,          // block index
    private val onLocationClick: (Int) -> Unit,
    private val onDeleteBlock: (Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val TYPE_TEXT     = 0
        const val TYPE_IMAGE    = 1
        const val TYPE_CHECKBOX = 2
        const val TYPE_STICKER  = 3
        const val TYPE_LOCATION = 4
    }

    override fun getItemViewType(position: Int) = when (blocks[position].type) {
        BlockType.TEXT     -> TYPE_TEXT
        BlockType.IMAGE    -> TYPE_IMAGE
        BlockType.CHECKBOX -> TYPE_CHECKBOX
        BlockType.STICKER  -> TYPE_STICKER
        BlockType.LOCATION -> TYPE_LOCATION
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_TEXT     -> TextVH(inf.inflate(R.layout.item_block_text, parent, false))
            TYPE_IMAGE    -> ImageVH(inf.inflate(R.layout.item_block_image, parent, false))
            TYPE_CHECKBOX -> CheckboxVH(inf.inflate(R.layout.item_block_checkbox, parent, false))
            TYPE_STICKER  -> StickerVH(inf.inflate(R.layout.item_block_sticker, parent, false))
            TYPE_LOCATION -> LocationVH(inf.inflate(R.layout.item_block_location, parent, false))
            else          -> TextVH(inf.inflate(R.layout.item_block_text, parent, false))
        }
    }

    override fun getItemCount() = blocks.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val block = blocks[position]
        when (holder) {
            is TextVH     -> holder.bind(block, position)
            is ImageVH    -> holder.bind(block, position)
            is CheckboxVH -> holder.bind(block, position)
            is StickerVH  -> holder.bind(block)
            is LocationVH -> holder.bind(block, position)
        }
    }

    // ── Text ViewHolder ───────────────────────────────────────────────────────
    inner class TextVH(view: View) : RecyclerView.ViewHolder(view) {
        private val et: EditText = view.findViewById(R.id.etBlockText)
        private val btnBold: TextView      = view.findViewById(R.id.btnFmtBold)
        private val btnItalic: TextView    = view.findViewById(R.id.btnFmtItalic)
        private val btnUnderline: TextView = view.findViewById(R.id.btnFmtUnderline)
        private val btnLink: TextView      = view.findViewById(R.id.btnFmtLink)
        private val btnDelete: TextView    = view.findViewById(R.id.btnDeleteBlock)

        fun bind(block: JournalBlock, pos: Int) {
            // set text without triggering watcher
            et.removeTextChangedListener(watcher)
            et.setText(buildSpannable(block))
            et.addTextChangedListener(watcher)

            // format button states
            updateFmtState(block)

            btnBold.setOnClickListener {
                block.bold = !block.bold
                refreshSpans(block)
                updateFmtState(block)
            }
            btnItalic.setOnClickListener {
                block.italic = !block.italic
                refreshSpans(block)
                updateFmtState(block)
            }
            btnUnderline.setOnClickListener {
                block.underline = !block.underline
                refreshSpans(block)
                updateFmtState(block)
            }
            btnLink.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onLocationClick(p)
            }
            btnDelete.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onDeleteBlock(p)
            }
        }

        private val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION && p in blocks.indices) blocks[p].text = s?.toString() ?: ""
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        private fun buildSpannable(block: JournalBlock): SpannableString {
            val ss = SpannableString(block.text)
            if (block.text.isEmpty()) return ss
            if (block.bold)      ss.setSpan(StyleSpan(Typeface.BOLD),   0, ss.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (block.italic)    ss.setSpan(StyleSpan(Typeface.ITALIC), 0, ss.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (block.underline) ss.setSpan(UnderlineSpan(),            0, ss.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return ss
        }

        private fun refreshSpans(block: JournalBlock) {
            et.setText(buildSpannable(block))
            et.setSelection(et.text?.length ?: 0)
        }

        private fun updateFmtState(block: JournalBlock) {
            val yellow = itemView.context.getColor(R.color.primary_yellow)
            val hint   = itemView.context.getColor(R.color.text_hint)
            btnBold.setTextColor(if (block.bold) yellow else hint)
            btnItalic.setTextColor(if (block.italic) yellow else hint)
            btnUnderline.setTextColor(if (block.underline) yellow else hint)
            btnLink.setTextColor(if (block.linkUrl.isNotEmpty()) yellow else hint)
        }
    }

    // ── Image ViewHolder ──────────────────────────────────────────────────────
    inner class ImageVH(view: View) : RecyclerView.ViewHolder(view) {
        private val img: ImageView   = view.findViewById(R.id.ivBlockImage)
        private val btnDel: ImageView = view.findViewById(R.id.btnDeleteBlock)
        fun bind(block: JournalBlock, pos: Int) {
            if (block.imageUri.isNotEmpty()) {
                Glide.with(img).load(Uri.parse(block.imageUri)).centerCrop().into(img)
            }
            img.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onImageClick(p)
            }
            btnDel.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onDeleteBlock(p)
            }
        }
    }

    // ── Checkbox ViewHolder ───────────────────────────────────────────────────
    inner class CheckboxVH(view: View) : RecyclerView.ViewHolder(view) {
        private val cb: CheckBox = view.findViewById(R.id.cbBlock)
        private val et: EditText = view.findViewById(R.id.etBlockChecklist)
        private val btnDel: ImageView = view.findViewById(R.id.btnDeleteBlock)

        private val textWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION && p in blocks.indices) {
                    blocks[p].text = s?.toString() ?: ""
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        init {
            itemView.setOnClickListener {
                et.requestFocus()
                val imm = itemView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
            }

            et.setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_DONE ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                    et.clearFocus()
                    val imm = itemView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(et.windowToken, 0)
                    true
                } else {
                    false
                }
            }
        }

        fun bind(block: JournalBlock, pos: Int) {
            // Unbind listeners before mutating state
            cb.setOnCheckedChangeListener(null)
            cb.isChecked = block.checked

            et.removeTextChangedListener(textWatcher)
            et.setText(block.text)
            updateCheckedVisuals(block.checked)
            et.addTextChangedListener(textWatcher)

            cb.setOnCheckedChangeListener { _, isChecked ->
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION && p in blocks.indices) {
                    blocks[p].checked = isChecked
                    updateCheckedVisuals(isChecked)
                }
            }

            btnDel.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) {
                    onDeleteBlock(p)
                }
            }
        }

        private fun updateCheckedVisuals(isChecked: Boolean) {
            val context = itemView.context
            if (isChecked) {
                et.paintFlags = et.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                et.setTextColor(ContextCompat.getColor(context, R.color.text_hint))
            } else {
                et.paintFlags = et.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                et.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }
        }
    }

    // ── Sticker ViewHolder ────────────────────────────────────────────────────
    inner class StickerVH(view: View) : RecyclerView.ViewHolder(view) {
        private val tv: TextView   = view.findViewById(R.id.tvSticker)
        private val btnDel: ImageView = view.findViewById(R.id.btnDeleteBlock)
        fun bind(block: JournalBlock) {
            tv.text = block.stickerEmoji
            btnDel.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onDeleteBlock(p)
            }
        }
    }

    // ── Location ViewHolder ───────────────────────────────────────────────────
    inner class LocationVH(view: View) : RecyclerView.ViewHolder(view) {
        private val tvName: TextView    = view.findViewById(R.id.tvLocationName)
        private val tvAddr: TextView    = view.findViewById(R.id.tvLocationAddr)
        private val btnEdit: ImageView  = view.findViewById(R.id.btnEditLocation)
        private val btnDel: ImageView   = view.findViewById(R.id.btnDeleteBlock)
        fun bind(block: JournalBlock, pos: Int) {
            tvName.text = block.locationName.ifEmpty { "Unnamed Location" }
            tvAddr.text = block.locationAddress
            btnEdit.setOnClickListener {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onLocationClick(p)
            }
            btnDel.setOnClickListener  {
                val p = bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onDeleteBlock(p)
            }
        }
    }
}
