package com.identity.build

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.identity.build.data.AppData
import com.identity.build.data.DayEntry
import com.identity.build.data.Doc
import com.identity.build.data.Item
import com.identity.build.data.Operation
import com.identity.build.data.Repo
import com.identity.build.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    private val _data = MutableStateFlow(repo.load())
    val data: StateFlow<AppData> = _data
    private var saveJob: Job? = null

    fun update(f: (AppData) -> AppData) {
        _data.value = f(_data.value)
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            repo.save(_data.value)
        }
    }

    /** Write to disk right away (called when the app goes to the background). */
    fun flush() {
        saveJob?.cancel()
        val snapshot = _data.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }

    fun upsertDay(e: DayEntry) = update { d -> d.copy(days = d.days.filter { it.date != e.date } + e) }
    fun clearDay(date: String) = update { d -> d.copy(days = d.days.filter { it.date != date }) }

    fun upsertOp(o: Operation) = update { d ->
        val i = d.operations.indexOfFirst { it.id == o.id }
        val list = if (i >= 0) d.operations.toMutableList().also { it[i] = o } else d.operations + o
        d.copy(operations = list.sortedBy { it.start })
    }
    fun deleteOp(id: String) = update { d -> d.copy(operations = d.operations.filter { it.id != id }) }

    fun upsertItem(x: Item) = update { d ->
        val i = d.items.indexOfFirst { it.id == x.id }
        d.copy(items = if (i >= 0) d.items.toMutableList().also { it[i] = x } else d.items + x)
    }
    fun deleteItem(id: String) = update { d -> d.copy(items = d.items.filter { it.id != id }) }

    fun upsertDoc(x: Doc) = update { d ->
        val i = d.docs.indexOfFirst { it.id == x.id }
        d.copy(docs = if (i >= 0) d.docs.toMutableList().also { it[i] = x } else d.docs + x)
    }
    fun deleteDoc(id: String) = update { d -> d.copy(docs = d.docs.filter { it.id != id }) }

    fun setSettings(s: Settings) = update { d -> d.copy(settings = s) }
    fun replaceAll(newData: AppData) = update { newData }
}
