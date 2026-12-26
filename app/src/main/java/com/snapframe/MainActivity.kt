package com.snapframe

import androidx.activity.ComponentActivity
import android.os.Bundle
import android.content.Intent
import android.content.ContentValues
import android.provider.MediaStore
import android.os.Build
import android.graphics.*
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.hypot

data class PhotoHole(val left: Float, val top: Float, val right: Float, val bottom: Float, val shape: String = "RECTANGLE") {
    fun width() = right - left
    fun height() = bottom - top
}

class MainActivity : ComponentActivity() {
    private lateinit var preview: TemplatePreview
    private lateinit var status: TextView
    private var sourceBitmap: Bitmap? = null
    private val holes = mutableListOf<PhotoHole>()
    private val capturedPhotos = mutableListOf<Bitmap?>()
    private var selectedTemplateName: String = "Template"
    private var activePhotoIndex: Int = 0
    private lateinit var photoSlotLabel: TextView
    private var pendingCameraFile: File? = null
    private var lastExportUri: Uri? = null

    private val requestStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) createPhotoStrip()
            else status.text = "Storage permission is needed to save to Pictures/SnapFrame."
        }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pendingCameraFile
        pendingCameraFile = null
        var photoCaptured = false
        if (saved && file?.isFile == true) {
            try {
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                assignPhoto(decodeImage(uri))
                photoCaptured = true
                status.text = "Photo ${activePhotoIndex + 1} updated. You can retake or replace any slot."
            } catch (e: Exception) {
                status.text = "Couldn't load captured photo: ${e.message}"
            } finally {
                file.delete()
            }
        } else {
            file?.delete()
            status.text = if (saved) "Camera photo wasn't saved." else "Camera capture cancelled."
        }
        if (photoCaptured) {
            activePhotoIndex = (activePhotoIndex + 1).coerceAtMost((holes.size - 1).coerceAtLeast(0))
            updatePhotoSlotLabel()
        }
    }

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            assignPhoto(decodeImage(uri))
            status.text = "Gallery photo placed in slot ${activePhotoIndex + 1}."
            activePhotoIndex = (activePhotoIndex + 1).coerceAtMost((holes.size - 1).coerceAtLeast(0))
            updatePhotoSlotLabel()
        } catch (e: Exception) { status.text = "Couldn't load photo: ${e.message}" }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) loadTemplate(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildWelcomeScreen()
    }

    private fun buildWelcomeScreen() {
        val root = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(22, 4, 11))
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 44, 28, 28)
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.rgb(22, 4, 11))
            minimumHeight = resources.displayMetrics.heightPixels
        }

        page.addView(TextView(this).apply {
            text = "SNAPFRAME"
            textSize = 38f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Color.rgb(221, 184, 107))
            gravity = Gravity.CENTER
        })
        page.addView(TextView(this).apply {
            text = "Your memories, beautifully framed."
            textSize = 16f
            typeface = Typeface.create("serif", Typeface.ITALIC)
            setTextColor(Color.rgb(247, 235, 213))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 32)
        })

        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 18)
            setBackgroundColor(Color.rgb(39, 8, 19))
            gravity = Gravity.CENTER
        }
        frame.addView(TextView(this).apply {
            text = "PHOTO BOOTH"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.rgb(221, 184, 107))
            gravity = Gravity.CENTER
        })
        frame.addView(TextView(this).apply {
            text = "10"
            textSize = 54f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        frame.addView(TextView(this).apply {
            text = "beautiful frame designs"
            textSize = 13f
            setTextColor(Color.rgb(247, 235, 213))
            gravity = Gravity.CENTER
        })
        page.addView(frame, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 })

        fun addGoldButton(label: String, action: () -> Unit) {
            page.addView(Button(this).apply {
                text = label
                textSize = 17f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.rgb(22, 4, 11))
                setBackgroundColor(Color.rgb(221, 184, 107))
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(-1, 58).apply { bottomMargin = 10 })
        }

        fun addOutlineButton(label: String, action: () -> Unit) {
            page.addView(Button(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.rgb(247, 235, 213))
                setBackgroundColor(Color.rgb(59, 7, 24))
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(-1, 52).apply { bottomMargin = 8 })
        }

        addGoldButton("STEP INSIDE") { buildTemplateScreen() }
        addOutlineButton("BROWSE TEMPLATES") { buildTemplateScreen() }
        addOutlineButton("IMPORT YOUR OWN FRAME") { buildTemplateScreen(); pickImage.launch("image/*") }
        addOutlineButton("MY TEMPLATES") { buildTemplateScreen(); showSavedTemplates() }

        page.addView(TextView(this).apply {
            text = "OFFLINE  ·  PRIVATE  ·  INSTANT"
            textSize = 10f
            setTextColor(Color.rgb(221, 184, 107))
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        })

        root.addView(page)
        setContentView(root)
    }

    private fun buildTemplateScreen() {
        buildScreen()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 22, 18, 14)
            setBackgroundColor(Color.rgb(39, 8, 19))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(Button(this).apply {
            text = "‹ HOME"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(59, 7, 24))
            setOnClickListener { buildWelcomeScreen() }
        }, LinearLayout.LayoutParams(82, 44))
        val title = TextView(this).apply {
            text = "SNAPFRAME"
            textSize = 27f
            setTextColor(Color.rgb(224, 184, 103))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        header.addView(title, LinearLayout.LayoutParams(0, 42, 1f))
        page.addView(header)
        val subtitle = TextView(this).apply {
            text = "YOUR PERSONAL PHOTO BOOTH STUDIO"
            textSize = 11f
            setTextColor(Color.rgb(222, 198, 176))
        }
        page.addView(subtitle)
        val import = Button(this).apply {
            text = "＋  IMPORT YOUR OWN TEMPLATE"
            setOnClickListener { pickImage.launch("image/*") }
        }
        page.addView(import, LinearLayout.LayoutParams(-1, 52).apply { topMargin = 14 })
        val section = TextView(this).apply {
            text = "START WITH A PREMADE TEMPLATE"
            textSize = 12f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        page.addView(section, LinearLayout.LayoutParams(-1, 38).apply { topMargin = 8 })
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val presets = listOf(
            Triple("01.jpg", "Classic Film Strip", "4 stacked photo spaces"),
            Triple("02.jpg", "Burgundy Frame", "4 stacked photo spaces"),
            Triple("03.jpg", "Polka Dot Grid", "4 photo spaces"),
            Triple("04.jpg", "Dream a Little Dream", "3 stacked photo spaces"),
            Triple("05.jpg", "Story of Love", "2 photo spaces"),
            Triple("06.jpg", "Hollywood", "2 photo spaces"),
            Triple("07.jpg", "Heart Locket Collection", "Design preview sheet"),
            Triple("08.jpg", "Polka Dot Chic Collection", "Design preview sheet"),
            Triple("09.jpg", "35mm Collection", "Design preview sheet"),
            Triple("10.jpg", "Swan Lake Collection", "Design preview sheet")
        )
        presets.forEach { item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(10, 8, 10, 8)
                setBackgroundColor(Color.rgb(68, 22, 34))
            }
            val thumb = ImageView(this).apply {
                val bmp = assets.open("presets/${item.first}").use { BitmapFactory.decodeStream(it) }
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            card.addView(thumb, LinearLayout.LayoutParams(76, 96))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12, 0, 4, 0) }
            texts.addView(TextView(this).apply {
                text = item.second; textSize = 15f; setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            })
            texts.addView(TextView(this).apply {
                text = item.third; textSize = 11f; setTextColor(Color.LTGRAY)
            })
            card.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val use = Button(this).apply {
                text = "USE"
                setOnClickListener { loadPreset(item.first, item.second) }
            }
            card.addView(use)
            list.addView(card, LinearLayout.LayoutParams(-1, 112).apply { bottomMargin = 8 })
        }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        preview = TemplatePreview(this)
        preview.onRegionsChanged = { change, index ->
            when (change) {
                "ADD" -> {
                    while (capturedPhotos.size < index) capturedPhotos.add(null)
                    capturedPhotos.add(null)
                    if (activePhotoIndex >= holes.size) activePhotoIndex = (holes.size - 1).coerceAtLeast(0)
                }
                "DELETE" -> {
                    if (index in capturedPhotos.indices) {
                        capturedPhotos.removeAt(index)?.takeIf { !it.isRecycled }?.recycle()
                    }
                    if (activePhotoIndex >= holes.size) activePhotoIndex = (holes.size - 1).coerceAtLeast(0)
                }
            }
            updatePhotoSlotLabel()
            status.text = when (change) {
                "ADD" -> "Photo space added. Existing photos were kept."
                "DELETE" -> "Photo space deleted. Other photos were kept."
                else -> "Photo slot updated. Existing photos were kept."
            }
        }
        preview.onSlotTapped = { index ->
            activePhotoIndex = index
            updatePhotoSlotLabel()
            status.text = "Photo slot ${index + 1} selected. Capture or import a photo to replace it."
        }
        page.addView(preview, LinearLayout.LayoutParams(-1, 230).apply { topMargin = 8 })
        status = TextView(this).apply {
            text = "Choose a premade design or import your own."
            textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }
        page.addView(status, LinearLayout.LayoutParams(-1, 38))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "DETECT SPACES"
            setOnClickListener { detectSpaces() }
        }, LinearLayout.LayoutParams(0, 50, 1f))
        row.addView(Button(this).apply {
            text = "EDIT SPACES"
            setOnClickListener {
                preview.editMode = !preview.editMode
                text = if (preview.editMode) "DONE EDITING" else "EDIT SPACES"
                status.text = if (preview.editMode)
                    "EDIT MODE: drag empty space to add; drag a box to move; drag its yellow corner to resize."
                else "Editing finished. ${holes.size} photo space(s) selected."
                preview.invalidate()
            }
        }, LinearLayout.LayoutParams(0, 50, 1f))
        row.addView(Button(this).apply {
            text = "DELETE SELECTED"
            setOnClickListener {
                if (!preview.deleteSelected()) status.text = "Select a space in EDIT SPACES first."
            }
        }, LinearLayout.LayoutParams(0, 50, 1f))
        row.addView(Button(this).apply {
            text = "SLOT SHAPE"
            setOnClickListener {
                val choices = arrayOf("Rectangle", "Rounded", "Oval", "Heart")
                android.app.AlertDialog.Builder(this@MainActivity).setTitle("PHOTO SLOT SHAPE")
                    .setItems(choices) { _, which ->
                        val shape = arrayOf("RECTANGLE", "ROUNDED", "OVAL", "HEART")[which]
                        if (preview.setSelectedShape(shape)) status.text = "Selected photo slot shape: ${choices[which]}"
                        else status.text = "Select a photo space in EDIT SPACES first."
                    }.setNegativeButton("CANCEL", null).show()
            }
        }, LinearLayout.LayoutParams(0, 50, 1f))
        row.addView(Button(this).apply {
            text = "CLEAR"
            setOnClickListener { holes.clear(); clearCapturedPhotos(); activePhotoIndex = 0; preview.clearSelection(); preview.invalidate(); updateStatus() }
        }, LinearLayout.LayoutParams(0, 50, 1f))
        page.addView(row)
        val slotRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        slotRow.addView(Button(this).apply { text = "◀ SLOT"; setOnClickListener {
            if (holes.isNotEmpty()) activePhotoIndex = (activePhotoIndex - 1).coerceAtLeast(0)
            updatePhotoSlotLabel()
        } }, LinearLayout.LayoutParams(0, 46, 1f))
        photoSlotLabel = TextView(this).apply { text = "PHOTO 1 / 0"; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        slotRow.addView(photoSlotLabel, LinearLayout.LayoutParams(0, 46, 1.2f))
        slotRow.addView(Button(this).apply { text = "SLOT ▶"; setOnClickListener {
            if (holes.isNotEmpty()) activePhotoIndex = (activePhotoIndex + 1).coerceAtMost(holes.lastIndex)
            updatePhotoSlotLabel()
        } }, LinearLayout.LayoutParams(0, 46, 1f))
        page.addView(slotRow)
        val cameraRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        cameraRow.addView(Button(this).apply {
            text = "TAKE PHOTO"
            setOnClickListener {
                if (sourceBitmap == null) status.text = "Choose a template first."
                else if (holes.isEmpty()) status.text = "Detect photo spaces first."
                else launchCamera()
            }
        }, LinearLayout.LayoutParams(0, 52, 1f))
        cameraRow.addView(Button(this).apply {
            text = "GALLERY PHOTO"
            setOnClickListener {
                if (sourceBitmap == null || holes.isEmpty()) status.text = "Choose a template and define photo spaces first."
                else pickPhoto.launch("image/*")
            }
        }, LinearLayout.LayoutParams(0, 52, 1f))
        cameraRow.addView(Button(this).apply {
            text = "CREATE PHOTO STRIP"
            setOnClickListener { requestExportPermission() }
        }, LinearLayout.LayoutParams(0, 52, 1f))
        page.addView(cameraRow)
        val savedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        savedRow.addView(Button(this).apply {
            text = "SAVE TEMPLATE"
            setOnClickListener { saveCurrentTemplate() }
        }, LinearLayout.LayoutParams(0, 48, 1f))
        savedRow.addView(Button(this).apply {
            text = "MY TEMPLATES"
            setOnClickListener { showSavedTemplates() }
        }, LinearLayout.LayoutParams(0, 48, 1f))
        savedRow.addView(Button(this).apply {
            text = "SHARE LAST"
            setOnClickListener { shareLastExport() }
        }, LinearLayout.LayoutParams(0, 48, 1f))
        page.addView(savedRow)
        setContentView(page)
    }

    private fun launchCamera() {
        try {
            val folder = File(cacheDir, "camera").apply { mkdirs() }
            val file = File.createTempFile("snapframe_", ".jpg", folder)
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            takePhoto.launch(uri)
        } catch (e: Exception) {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            status.text = "Couldn't open the camera: ${e.message}"
        }
    }

    private fun assignPhoto(bitmap: Bitmap) {
        while (capturedPhotos.size < activePhotoIndex) capturedPhotos.add(null)
        if (capturedPhotos.size == activePhotoIndex) capturedPhotos.add(bitmap)
        else {
            capturedPhotos[activePhotoIndex]?.takeIf { it !== bitmap && !it.isRecycled }?.recycle()
            capturedPhotos[activePhotoIndex] = bitmap
        }
    }

    private fun clearCapturedPhotos() {
        capturedPhotos.forEach { it?.takeIf { bitmap -> !bitmap.isRecycled }?.recycle() }
        capturedPhotos.clear()
    }

    private fun setSourceBitmap(bitmap: Bitmap) {
        sourceBitmap?.takeIf { it !== bitmap && !it.isRecycled }?.recycle()
        sourceBitmap = bitmap
    }

    private fun decodeImage(uri: Uri, maxDimension: Int = 2400): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) throw IllegalArgumentException("Image could not be opened")
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Unsupported or corrupted image")
        }
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) throw IllegalArgumentException("Image could not be opened")
            BitmapFactory.decodeStream(stream, null, options)
                ?: throw IllegalArgumentException("Image could not be decoded")
        }
    }

    private fun shareLastExport() {
        val uri = lastExportUri
        if (uri == null) {
            status.text = "Create a photo strip before sharing."
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newUri(contentResolver, "SNAPFRAME photo", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share your SNAPFRAME photo"))
    }

    private fun requestExportPermission() {
        if (Build.VERSION.SDK_INT < 29 &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestStoragePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        createPhotoStrip()
    }

    private fun loadPreset(fileName: String, displayName: String) {
        try {
            val bmp = assets.open("presets/$fileName").use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalArgumentException("Preset image could not be decoded")
            setSourceBitmap(bmp)
            selectedTemplateName = displayName
            clearCapturedPhotos()
            activePhotoIndex = 0
            holes.clear()
            preview.setTemplate(sourceBitmap!!, holes)
            updatePhotoSlotLabel()
            status.text = "$displayName selected. Tap DETECT SPACES to analyze it."
        } catch (e: Exception) {
            status.text = "Couldn't load preset: ${e.message}"
        }
    }

    private fun loadTemplate(uri: Uri) {
        try {
            val bitmap = decodeImage(uri, maxDimension = 3200)
            setSourceBitmap(bitmap)
            selectedTemplateName = "Imported template"
            clearCapturedPhotos()
            activePhotoIndex = 0
            holes.clear()
            preview.setTemplate(sourceBitmap!!, holes)
            updatePhotoSlotLabel()
            status.text = "Template loaded: ${bitmap.width} × ${bitmap.height}. Tap DETECT SPACES."
        } catch (e: Exception) {
            status.text = "Couldn't open that image: ${e.message}"
        }
    }

    private fun detectSpaces() {
        val bmp = sourceBitmap
        if (bmp == null) { status.text = "Import a template first."; return }
        holes.clear()
        holes.addAll(TemplateDetector.detect(bmp))
        clearCapturedPhotos()
        activePhotoIndex = 0
        updatePhotoSlotLabel()
        preview.invalidate()
        status.text = if (holes.isEmpty()) {
            "No openings detected. Tap EDIT SPACES and draw them manually."
        } else {
            "Found ${holes.size} candidate(s). Tap EDIT SPACES to add or remove openings."
        }
    }

    private fun createPhotoStrip() {
        val template = sourceBitmap
        if (template == null || holes.isEmpty()) {
            status.text = "Choose a template and detect its photo spaces first."
            return
        }
        if (capturedPhotos.size < holes.size || capturedPhotos.take(holes.size).any { it == null }) {
            val missing = (0 until holes.size).count { it >= capturedPhotos.size || capturedPhotos[it] == null }
            status.text = "Fill all photo slots first. $missing slot(s) still empty."
            return
        }
        try {
            val result = template.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(result)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            holes.forEachIndexed { index, hole ->
                val photo = capturedPhotos[index] ?: throw IllegalStateException("Photo slot ${index + 1} is empty")
                val target = RectF(
                    hole.left * result.width, hole.top * result.height,
                    hole.right * result.width, hole.bottom * result.height
                )
                // Center-crop each camera image to fill its assigned opening.
                val scale = max(target.width() / photo.width, target.height() / photo.height)
                val cropW = target.width() / scale
                val cropH = target.height() / scale
                val sx = (photo.width - cropW) / 2f
                val sy = (photo.height - cropH) / 2f
                val src = Rect(
                    sx.toInt().coerceAtLeast(0),
                    sy.toInt().coerceAtLeast(0),
                    (sx + cropW).toInt().coerceAtMost(photo.width),
                    (sy + cropH).toInt().coerceAtMost(photo.height)
                )
                val save = canvas.save()
                canvas.clipPath(photoShapePath(target, hole.shape))
                canvas.drawBitmap(photo, src, target, paint)
                canvas.restoreToCount(save)
            }
            // Draw the original design again so its borders and decorations sit above the photos.
            // This prototype uses the same source bitmap as an overlay; photo slots must be transparent
            // or the overlay will cover the inserted photos. Use detected white/gray openings as a mask.
            val overlay = template.copy(Bitmap.Config.ARGB_8888, true)
            val overlayCanvas = Canvas(overlay)
            val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
            holes.forEach { h ->
                val maskRect = RectF(h.left * overlay.width, h.top * overlay.height, h.right * overlay.width, h.bottom * overlay.height)
                overlayCanvas.drawPath(photoShapePath(maskRect, h.shape), clearPaint)
            }
            clearPaint.xfermode = null
            canvas.drawBitmap(overlay, 0f, 0f, paint)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "SNAPFRAME_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnapFrame")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Couldn't create image file")
            contentResolver.openOutputStream(uri).use { stream ->
                if (stream == null || !result.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    throw IllegalStateException("Couldn't save image")
                }
            }
            lastExportUri = uri
            status.text = "Saved to Pictures/SnapFrame. (Template: $selectedTemplateName)"
            result.recycle()
            overlay.recycle()
        } catch (e: Exception) {
            status.text = "Couldn't create strip: ${e.message}"
        }
    }

    private fun saveCurrentTemplate() {
        val bitmap = sourceBitmap
        if (bitmap == null || holes.isEmpty()) {
            status.text = "Choose a template and define its photo spaces before saving."
            return
        }
        try {
            val folder = File(filesDir, "saved_templates").apply { mkdirs() }
            val safeName = selectedTemplateName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "Template" }
            val stamp = System.currentTimeMillis()
            val imageFile = File(folder, "${safeName}_$stamp.png")
            FileOutputStream(imageFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val data = JSONObject().apply {
                put("name", selectedTemplateName)
                put("image", imageFile.name)
                put("holes", JSONArray().also { array -> holes.forEach { h ->
                    array.put(JSONObject().put("left", h.left).put("top", h.top).put("right", h.right).put("bottom", h.bottom).put("shape", h.shape))
                } })
            }
            File(folder, "${safeName}_$stamp.json").writeText(data.toString())
            status.text = "Saved '$selectedTemplateName' to My Templates on this device."
        } catch (e: Exception) {
            status.text = "Couldn't save template: ${e.message}"
        }
    }

    private fun showSavedTemplates() {
        val folder = File(filesDir, "saved_templates")
        val files = folder.listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.isEmpty()) {
            status.text = "No saved templates yet. Set up a design, then tap SAVE TEMPLATE."
            return
        }
        val labels = files.map { file ->
            try { JSONObject(file.readText()).optString("name", file.nameWithoutExtension) }
            catch (_: Exception) { file.nameWithoutExtension }
        }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("MY TEMPLATES")
            .setItems(labels) { _, which -> loadSavedTemplate(files[which]) }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    private fun loadSavedTemplate(metaFile: File) {
        try {
            val data = JSONObject(metaFile.readText())
            val imageFile = File(metaFile.parentFile, data.getString("image"))
            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath) ?: error("Saved image is unavailable")
            setSourceBitmap(bitmap)
            selectedTemplateName = data.optString("name", "Saved template")
            holes.clear()
            activePhotoIndex = 0
            val array = data.getJSONArray("holes")
            for (i in 0 until array.length()) {
                val h = array.getJSONObject(i)
                holes.add(PhotoHole(h.getDouble("left").toFloat(), h.getDouble("top").toFloat(), h.getDouble("right").toFloat(), h.getDouble("bottom").toFloat(), h.optString("shape", "RECTANGLE")))
            }
            clearCapturedPhotos()
            preview.setTemplate(sourceBitmap!!, holes)
            preview.clearSelection()
            updatePhotoSlotLabel()
            status.text = "Loaded '$selectedTemplateName' with ${holes.size} photo spaces."
        } catch (e: Exception) {
            status.text = "Couldn't load saved template: ${e.message}"
        }
    }

    private fun updateStatus() { status.text = "Cleared selections. ${holes.size} spaces selected."; activePhotoIndex = 0; updatePhotoSlotLabel() }

    private fun updatePhotoSlotLabel() {
        if (!::photoSlotLabel.isInitialized) return
        photoSlotLabel.text = if (holes.isEmpty()) "NO PHOTO SLOTS" else "PHOTO ${activePhotoIndex + 1} / ${holes.size}  ·  ${if (activePhotoIndex < capturedPhotos.size && capturedPhotos[activePhotoIndex] != null) "FILLED" else "EMPTY"}"
    }
}

private fun photoShapePath(rect: RectF, shape: String): Path {
    val path = Path()
    when (shape) {
        "OVAL" -> path.addOval(rect, Path.Direction.CW)
        "ROUNDED" -> path.addRoundRect(rect, min(rect.width(), rect.height()) * 0.16f, min(rect.width(), rect.height()) * 0.16f, Path.Direction.CW)
        "HEART" -> {
            val w = rect.width(); val h = rect.height()
            path.moveTo(rect.centerX(), rect.bottom)
            path.cubicTo(rect.left - w * 0.08f, rect.top + h * 0.48f, rect.left + w * 0.18f, rect.top - h * 0.08f, rect.centerX(), rect.top + h * 0.28f)
            path.cubicTo(rect.right - w * 0.18f, rect.top - h * 0.08f, rect.right + w * 0.08f, rect.top + h * 0.48f, rect.centerX(), rect.bottom)
            path.close()
        }
        else -> path.addRect(rect, Path.Direction.CW)
    }
    return path
}

class TemplatePreview(context: android.content.Context) : View(context) {
    private var bitmap: Bitmap? = null
    private var regions: List<PhotoHole> = emptyList()
    var editMode: Boolean = false
    var onRegionsChanged: ((String, Int) -> Unit)? = null
    var onSlotTapped: ((Int) -> Unit)? = null
    private var selectedIndex = -1
    private var gesture = Gesture.NONE
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var imageRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 70, 80); style = Paint.Style.STROKE; strokeWidth = 3f }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FF4650; style = Paint.Style.FILL }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = 4f }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; style = Paint.Style.FILL }
    private enum class Gesture { NONE, ADD, MOVE, RESIZE }

    fun setTemplate(b: Bitmap, holes: List<PhotoHole>) { bitmap = b; regions = holes; selectedIndex = -1; invalidate() }
    fun clearSelection() { selectedIndex = -1; invalidate() }
    fun setSelectedShape(shape: String): Boolean {
        val list = regions as? MutableList<PhotoHole> ?: return false
        if (selectedIndex !in list.indices) return false
        val old = list[selectedIndex]
        list[selectedIndex] = old.copy(shape = shape)
        onRegionsChanged?.invoke("SHAPE", selectedIndex); invalidate(); return true
    }
    fun deleteSelected(): Boolean {
        val list = regions as? MutableList<PhotoHole> ?: return false
        if (selectedIndex !in list.indices) return false
        val removedIndex = selectedIndex
        list.removeAt(removedIndex); selectedIndex = -1; onRegionsChanged?.invoke("DELETE", removedIndex); invalidate(); return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(35, 10, 18))
        val b = bitmap ?: run {
            paint.color = Color.LTGRAY; paint.textSize = 16f
            canvas.drawText("Your template preview appears here", 18f, height / 2f, paint); return
        }
        val scale = min(width.toFloat() / b.width, height.toFloat() / b.height)
        val w = b.width * scale; val h = b.height * scale
        val l = (width - w) / 2f; val t = (height - h) / 2f
        imageRect = RectF(l, t, l + w, t + h)
        canvas.drawBitmap(b, null, imageRect, paint)
        regions.forEachIndexed { index, r ->
            val rect = toScreen(r)
            val shapePath = photoShapePath(rect, r.shape)
            canvas.drawPath(shapePath, fill); canvas.drawPath(shapePath, outline)
            if (index == selectedIndex) {
                canvas.drawPath(shapePath, selectedPaint)
                canvas.drawCircle(rect.right, rect.bottom, 9f, handlePaint)
            }
        }
        if (editMode) {
            paint.color = Color.WHITE; paint.textSize = 11f
            canvas.drawText("EDIT · drag blank to add · drag slot to move · yellow handle to resize", 8f, height - 10f, paint)
        }
    }

    private fun toScreen(r: PhotoHole) = RectF(
        imageRect.left + r.left * imageRect.width(), imageRect.top + r.top * imageRect.height(),
        imageRect.left + r.right * imageRect.width(), imageRect.top + r.bottom * imageRect.height()
    )

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (bitmap == null) return false
        val list = regions as? MutableList<PhotoHole> ?: return false
        when (event.action) {
            android.view.MotionEvent.ACTION_DOWN -> {
                if (!imageRect.contains(event.x, event.y)) return false
                if (!editMode) {
                    val tapped = regions.indices.reversed().firstOrNull { toScreen(regions[it]).contains(event.x, event.y) }
                    if (tapped != null) { onSlotTapped?.invoke(tapped); invalidate(); return true }
                    return false
                }
                downX = event.x; downY = event.y; lastX = event.x; lastY = event.y
                val handleIndex = regions.indices.firstOrNull { i ->
                    val r = toScreen(regions[i]); hypot((event.x - r.right).toDouble(), (event.y - r.bottom).toDouble()) <= 24.0 && i == selectedIndex
                }
                val hit = regions.indices.reversed().firstOrNull { toScreen(regions[it]).contains(event.x, event.y) }
                when {
                    handleIndex != null -> gesture = Gesture.RESIZE
                    hit != null -> { selectedIndex = hit; gesture = Gesture.MOVE }
                    else -> { selectedIndex = -1; gesture = Gesture.ADD }
                }
                invalidate(); return true
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = (event.x - lastX) / imageRect.width(); val dy = (event.y - lastY) / imageRect.height()
                if (gesture == Gesture.MOVE && selectedIndex in list.indices) {
                    val r = list[selectedIndex]
                    val width = r.width(); val height = r.height()
                    val left = (r.left + dx).coerceIn(0f, 1f - width); val top = (r.top + dy).coerceIn(0f, 1f - height)
                    list[selectedIndex] = r.copy(left = left, top = top, right = left + width, bottom = top + height)
                } else if (gesture == Gesture.RESIZE && selectedIndex in list.indices) {
                    val r = list[selectedIndex]
                    list[selectedIndex] = r.copy(right = (r.right + dx).coerceIn(r.left + 0.025f, 1f), bottom = (r.bottom + dy).coerceIn(r.top + 0.025f, 1f))
                }
                lastX = event.x; lastY = event.y; invalidate(); return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                if (gesture == Gesture.ADD) {
                    val x2 = event.x.coerceIn(imageRect.left, imageRect.right); val y2 = event.y.coerceIn(imageRect.top, imageRect.bottom)
                    val left = min(downX, x2); val right = max(downX, x2); val top = min(downY, y2); val bottom = max(downY, y2)
                    if (right - left > 18f && bottom - top > 18f) {
                        list.add(PhotoHole(((left-imageRect.left)/imageRect.width()).coerceIn(0f,1f), ((top-imageRect.top)/imageRect.height()).coerceIn(0f,1f), ((right-imageRect.left)/imageRect.width()).coerceIn(0f,1f), ((bottom-imageRect.top)/imageRect.height()).coerceIn(0f,1f)))
                        selectedIndex = list.lastIndex
                        onRegionsChanged?.invoke("ADD", selectedIndex)
                    }
                }
                gesture = Gesture.NONE; invalidate(); return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> { gesture = Gesture.NONE; invalidate(); return true }
        }
        return true
    }
}

/**
 * Offline heuristic detector:
 * - samples image on a reduced grid
 * - groups connected pixels with similar color
 * - keeps large, mostly-uniform regions with plausible photo-slot proportions
 *
 * This is a first-pass candidate finder, not a trained AI model. Decorative designs
 * and photographed templates can require manual correction.
 */
object TemplateDetector {
    private data class Cell(val x: Int, val y: Int)
    fun detect(bitmap: Bitmap): List<PhotoHole> {
        val maxSide = 420
        val factor = max(1, max(bitmap.width, bitmap.height) / maxSide)
        val w = max(1, bitmap.width / factor)
        val h = max(1, bitmap.height / factor)
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val visited = BooleanArray(w * h)
        val output = mutableListOf<PhotoHole>()
        val queue = IntArray(w * h)
        val minArea = (w * h * 0.0025f).toInt().coerceAtLeast(30)
        val maxArea = (w * h * 0.55f).toInt()

        fun rgbAt(x: Int, y: Int): Int = small.getPixel(x, y)
        fun similar(a: Int, b: Int): Boolean {
            val dr = Color.red(a) - Color.red(b)
            val dg = Color.green(a) - Color.green(b)
            val db = Color.blue(a) - Color.blue(b)
            return dr * dr + dg * dg + db * db < 22 * 22 * 3
        }

        for (y in 0 until h) for (x in 0 until w) {
            val start = y * w + x
            if (visited[start]) continue
            val seed = rgbAt(x, y)
            // Ignore near-transparent pixels only if they are actually transparent.
            var head = 0; var tail = 0
            queue[tail++] = start; visited[start] = true
            var minX = x; var maxX = x; var minY = y; var maxY = y
            var count = 0
            while (head < tail) {
                val idx = queue[head++]
                val cx = idx % w; val cy = idx / w
                count++
                minX = min(minX, cx); maxX = max(maxX, cx)
                minY = min(minY, cy); maxY = max(maxY, cy)
                val ns = intArrayOf(
                    if (cx > 0) idx - 1 else -1,
                    if (cx < w - 1) idx + 1 else -1,
                    if (cy > 0) idx - w else -1,
                    if (cy < h - 1) idx + w else -1
                )
                for (n in ns) if (n >= 0 && !visited[n]) {
                    val nx = n % w; val ny = n / w
                    if (similar(seed, rgbAt(nx, ny))) {
                        visited[n] = true
                        if (tail < queue.size) queue[tail++] = n
                    }
                }
                if (count > maxArea) break
            }
            if (count < minArea || count > maxArea) continue
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            val boxArea = bw * bh
            val fillRatio = count.toFloat() / boxArea.coerceAtLeast(1)
            val aspect = bw.toFloat() / bh.coerceAtLeast(1)
            if (fillRatio < 0.78f || aspect !in 0.22f..4.5f) continue
            if (bw < w * 0.08f || bh < h * 0.045f) continue
            // Exclude regions touching all image edges: usually the template background.
            if (minX == 0 && minY == 0 && maxX == w - 1 && maxY == h - 1) continue
            output.add(PhotoHole(
                minX.toFloat() / w, minY.toFloat() / h,
                (maxX + 1).toFloat() / w, (maxY + 1).toFloat() / h
            ))
        }
        small.recycle()
        // Remove nested/near-duplicate candidates and order top-to-bottom, left-to-right.
        val filtered = output.sortedByDescending { it.width() * it.height() }.fold(mutableListOf<PhotoHole>()) { acc, r ->
            if (acc.none { overlapRatio(it, r) > 0.82f }) acc.add(r)
            acc
        }
        return filtered.sortedWith(compareBy<PhotoHole> { it.top }.thenBy { it.left })
    }

    private fun overlapRatio(a: PhotoHole, b: PhotoHole): Float {
        val l = max(a.left, b.left); val t = max(a.top, b.top)
        val r = min(a.right, b.right); val bot = min(a.bottom, b.bottom)
        val inter = max(0f, r - l) * max(0f, bot - t)
        val area = min(a.width() * a.height(), b.width() * b.height())
        return if (area <= 0f) 0f else inter / area
    }
}
