package com.simats.myapp.ui.auth

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.simats.myapp.R
import com.simats.myapp.models.Photo
import com.simats.myapp.ui.FullscreenPhotoActivity
import com.simats.myapp.ui.PhotoStorage
import com.simats.myapp.ui.adapters.PhotoAdapter
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class PhotoBoothActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var fabCamera: FloatingActionButton
    private lateinit var adapter: PhotoAdapter
    private lateinit var photos: MutableList<Photo>

    private var catId: Int = -1
    private var tempPhotoPath: String? = null   // store latest capture path

    companion object {
        private const val CAMERA_REQUEST_CODE = 1001
        private const val PERMISSION_REQUEST_CAMERA = 2001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photo_booth)

        catId = intent.getIntExtra("catid", -1)
        val catName = intent.getStringExtra("catname") ?: "Photo Booth"

        supportActionBar?.title = "$catName's Photos"

        recyclerView = findViewById(R.id.recyclerViewPhotos)
        fabCamera = findViewById(R.id.fabCamera)

        photos = PhotoStorage.getPhotosForCat(this, catId).toMutableList()

        adapter = PhotoAdapter(
            photos,
            onClick = { pos -> showFullPhoto(photos[pos].url) },
            onLongClick = { pos -> showOptions(pos) }
        )

        recyclerView.layoutManager = GridLayoutManager(this, 2)
        recyclerView.adapter = adapter

        fabCamera.setOnClickListener { checkCameraPermissionAndOpen() }
    }

    private fun checkCameraPermissionAndOpen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                PERMISSION_REQUEST_CAMERA
            )
        } else {
            openCamera()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CAMERA) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openCamera() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)

        val photoFile = File(
            getExternalFilesDir("PhotoBooth"),
            "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        )

        tempPhotoPath = photoFile.absolutePath

        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            photoFile
        )

        intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)

        // Grant URI permission to camera activity
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

        if (intent.resolveActivity(packageManager) != null) {
            startActivityForResult(intent, CAMERA_REQUEST_CODE)
        } else {
            Toast.makeText(this, "Camera not available", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CAMERA_REQUEST_CODE && resultCode == RESULT_OK) {
            tempPhotoPath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    val newPhoto = Photo(file.absolutePath)
                    photos.add(newPhoto)
                    adapter.notifyItemInserted(photos.size - 1)
                    PhotoStorage.savePhotosForCat(this, catId, photos)
                }
                tempPhotoPath = null // clear after handling
            }
        }
    }

    private fun showFullPhoto(url: String) {
        val intent = Intent(this, FullscreenPhotoActivity::class.java)
        intent.putExtra("photos", ArrayList(photos))
        intent.putExtra("position", photos.indexOfFirst { it.url == url })
        startActivity(intent)
    }

    private fun showOptions(position: Int) {
        val photo = photos[position]
        val options = arrayOf("Delete", "Share")

        AlertDialog.Builder(this)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { // Delete
                        photos.removeAt(position)
                        adapter.notifyItemRemoved(position)
                        PhotoStorage.savePhotosForCat(this, catId, photos)
                        File(photo.url).delete()
                    }
                    1 -> { // Share
                        val file = File(photo.url)
                        val uri = FileProvider.getUriForFile(
                            this,
                            "${packageName}.fileprovider",
                            file
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/*"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(intent, "Share Photo"))
                    }
                }
            }
            .show()
    }
}
