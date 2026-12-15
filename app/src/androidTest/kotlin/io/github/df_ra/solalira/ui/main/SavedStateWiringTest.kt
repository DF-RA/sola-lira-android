package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.enableSavedStateHandles
import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.test.platform.app.InstrumentationRegistry
import io.github.df_ra.solalira.data.coversDir
import java.io.File
import org.junit.After
import org.junit.Test

/** The ViewModel as the real factory builds it, over the saved state that Android keeps while the app is away. */
class SavedStateWiringTest : AppTest() {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext

  /** What an activity is for a ViewModel: a place to store it and a saved state to restore. */
  private class Owner(restored: Bundle?) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry.createUnsafe(this)
    private val controller = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()
    override val lifecycle: Lifecycle = registry
    override val savedStateRegistry: SavedStateRegistry = controller.savedStateRegistry

    init {
      controller.performRestore(restored)
      enableSavedStateHandles()
      registry.currentState = Lifecycle.State.CREATED
    }

    fun save(): Bundle = Bundle().also { controller.performSave(it) }
  }

  private fun viewModelOf(owner: Owner): MainScreenViewModel {
    val extras =
      MutableCreationExtras().apply {
        this[SAVED_STATE_REGISTRY_OWNER_KEY] = owner
        this[VIEW_MODEL_STORE_OWNER_KEY] = owner
      }
    return ViewModelProvider.create(owner.viewModelStore, mainScreenViewModelFactory(context), extras)[MainScreenViewModel::class.java]
  }

  private companion object {
    const val PHOTO_NAME = "wiring.png"
  }

  private fun copies(): Int = coversDir(context).listFiles()?.size ?: 0

  @Test
  fun albumWaitingForAPhoto_survivesANewViewModelBuiltByTheRealFactory() {
    val photo = File(context.cacheDir, PHOTO_NAME)
    photo.outputStream().use { flatBitmap(Color.RED).compress(Bitmap.CompressFormat.PNG, 100, it) }
    val copiesBefore = copies()
    // The player's controller wants the main thread, as in the app.
    val firstOwner = Owner(restored = null)
    instrumentation.runOnMainSync { viewModelOf(firstOwner).onPickCoverFor("album:1") }
    val savedState = firstOwner.save()
    instrumentation.runOnMainSync { firstOwner.viewModelStore.clear() }

    // Android destroyed the activity and its ViewModel: the new one starts from what was saved.
    val secondOwner = Owner(savedState)
    instrumentation.runOnMainSync { viewModelOf(secondOwner).onCoverPicked(Uri.fromFile(photo).toString()) }

    // The photo is copied at once, as it had somewhere to go; the library has not loaded.
    awaitCondition { copies() == copiesBefore + 1 }
    instrumentation.runOnMainSync { secondOwner.viewModelStore.clear() }
  }

  @After
  fun deleteWhatTheTestLeft() {
    coversDir(context).listFiles()?.forEach { it.delete() }
    File(context.cacheDir, PHOTO_NAME).delete()
  }
}
