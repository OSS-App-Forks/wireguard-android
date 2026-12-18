/*
 * Copyright © 2017-2025 WireGuard LLC. All Rights Reserved.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.wireguard.android.fragment

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.databinding.ObservableField
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.wireguard.android.R
import com.wireguard.android.databinding.FilePickerDialogFragmentBinding
import com.wireguard.android.databinding.FilePickerListItemBinding
import com.wireguard.android.databinding.ObservableKeyedArrayList
import com.wireguard.android.databinding.ObservableKeyedRecyclerViewAdapter
import com.wireguard.android.model.KeyedFile
import com.wireguard.android.util.TunnelImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class FilePickerDialogFragment : DialogFragment() {
    private var binding: FilePickerDialogFragmentBinding? = null
    private val files = ObservableKeyedArrayList<String, KeyedFile>()
    private val currentPath = ObservableField<String>("")
    private var currentDirectory: File? = Environment.getExternalStorageDirectory()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            loadDirectory(currentDirectory ?: Environment.getExternalStorageDirectory())
        } else {
            Toast.makeText(requireContext(), R.string.no_configs_error, Toast.LENGTH_SHORT).show()
        }
    }

    private val manageStorageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
            loadDirectory(currentDirectory ?: Environment.getExternalStorageDirectory())
        } else {
            Toast.makeText(requireContext(), R.string.no_configs_error, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val binding = FilePickerDialogFragmentBinding.inflate(inflater, container, false)
        this.binding = binding
        binding.fragment = this
        binding.files = files
        binding.currentPath = currentPath
        binding.closeButton.setOnClickListener { dismiss() }

        binding.rowConfigurationHandler = object : ObservableKeyedRecyclerViewAdapter.RowConfigurationHandler<FilePickerListItemBinding, KeyedFile> {
            override fun onConfigureRow(binding: FilePickerListItemBinding, item: KeyedFile, position: Int) {
                binding.root.setOnClickListener {
                    if (item.file.isDirectory) {
                        loadDirectory(item.file)
                    } else {
                        val uri = Uri.fromFile(item.file)
                        val activity = requireActivity()
                        val appContext = activity.applicationContext
                        activity.lifecycleScope.launch {
                            TunnelImporter.importTunnel(appContext.contentResolver, uri) { message ->
                                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                            }
                        }
                        dismissAllowingStateLoss()
                    }
                }
            }
        }

        checkPermissionsAndLoad()
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private fun checkPermissionsAndLoad() {
        val context = context ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                    manageStorageLauncher.launch(intent)
                } catch (_: Throwable) {
                    Toast.makeText(context, R.string.no_configs_error, Toast.LENGTH_SHORT).show()
                }
                return
            }
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            return
        }
        loadDirectory(currentDirectory ?: Environment.getExternalStorageDirectory())
    }

    private fun loadDirectory(directory: File) {
        currentDirectory = directory
        currentPath.set(directory.canonicalPath)
        lifecycleScope.launch {
            val newFiles = withContext(Dispatchers.IO) {
                val list = ArrayList<KeyedFile>()
                try {
                    directory.parentFile?.let { parent ->
                        list.add(KeyedFile(parent, "../"))
                    }
                    val listing = directory.listFiles()
                    if (listing != null) {
                        listing.forEach { file ->
                            if (file.isDirectory || file.extension.lowercase() == "conf" || file.extension.lowercase() == "zip") {
                                list.add(KeyedFile(file))
                            }
                        }
                    } else {
                        // Fall back to storage roots if listFiles returns null
                        val storageManager: StorageManager? = requireContext().getSystemService()
                        storageManager?.storageVolumes?.forEach { volume ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                volume.directory?.let { list.add(KeyedFile(it, volume.getDescription(requireContext()))) }
                            } else {
                                @Suppress("DEPRECATION")
                                val file = StorageVolume::class.java.getMethod("getPathFile").invoke(volume) as File
                                list.add(KeyedFile(file, volume.getDescription(requireContext())))
                            }
                        }
                    }
                    list.sortWith { a, b ->
                        if (a.key == "../") -1
                        else if (b.key == "../") 1
                        else if (a.file.isDirectory && !b.file.isDirectory) -1
                        else if (!a.file.isDirectory && b.file.isDirectory) 1
                        else a.file.compareTo(b.file)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Error listing files", e)
                }
                list
            }
            files.clear()
            files.addAll(newFiles)
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    companion object {
        private const val TAG = "WireGuard/FilePickerDialogFragment"

        fun show(fragmentManager: FragmentManager) {
            if (fragmentManager.findFragmentByTag(TAG) == null) {
                FilePickerDialogFragment().show(fragmentManager, TAG)
            }
        }
    }
}
