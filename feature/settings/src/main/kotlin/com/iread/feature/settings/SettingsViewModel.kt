package com.iread.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iread.core.data.repo.ReaderPresetStore
import com.iread.core.data.repo.ReaderStyleStore
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 设置页 ViewModel。 */
class SettingsViewModel(
    private val styles: ReaderStyleStore,

    private val presets: ReaderPresetStore? = null,
) : ViewModel() {

    private val _style = MutableStateFlow(ReaderStyle.Default)
    val style: StateFlow<ReaderStyle> = _style.asStateFlow()

    private val _presetStyles = MutableStateFlow<Map<ReaderPresetId, ReaderStyle>>(emptyMap())

    val presetStyles: StateFlow<Map<ReaderPresetId, ReaderStyle>> = _presetStyles.asStateFlow()

    init {

        viewModelScope.launch {
            styles.observe().collect { _style.value = it }
        }

        if (presets != null) {
            viewModelScope.launch { _presetStyles.value = presets.load() }
        }
    }

    fun update(style: ReaderStyle) {
        val normalized = style.normalized()
        _style.value = normalized
        viewModelScope.launch { styles.save(normalized) }
    }

    fun applyPreset(id: ReaderPresetId) {
        val target = _presetStyles.value[id] ?: id.style
        update(target)
    }

    fun savePreset(id: ReaderPresetId) {
        val store = presets ?: return
        viewModelScope.launch {
            store.save(id, _style.value)
            _presetStyles.value = store.load()
        }
    }

    fun resetPreset(id: ReaderPresetId) {
        val store = presets ?: return
        viewModelScope.launch {
            store.reset(id)
            _presetStyles.value = store.load()
        }
    }

    fun resetToDefault() {
        viewModelScope.launch { _style.value = styles.reset() }
    }
}
