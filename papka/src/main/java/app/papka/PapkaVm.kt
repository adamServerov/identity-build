package app.papka

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.papka.data.Dates
import app.papka.data.Kind
import app.papka.data.Logic
import app.papka.data.Place
import app.papka.data.PlaceKind
import app.papka.data.Rec
import app.papka.data.Repo
import app.papka.data.Settings
import app.papka.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

class PapkaVm(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    private val _store = MutableStateFlow(repo.load())
    val store: StateFlow<Store> = _store
    private var saveJob: Job? = null

    private fun now(): String = LocalDateTime.now().withNano(0).toString()

    fun update(f: (Store) -> Store) {
        _store.value = f(_store.value)
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            repo.save(_store.value)
        }
    }

    fun flush() {
        saveJob?.cancel()
        val snapshot = _store.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }

    fun get(id: String): Rec? = _store.value.records.firstOrNull { it.id == id }

    fun newRec(kind: Kind = Kind.DOCUMENT, category: String = "", placeId: String? = null): Rec {
        val r = Rec(id = UUID.randomUUID().toString(), kind = kind, category = category, placeId = placeId, created = now(), updated = now(),
            date = if (kind == Kind.PAYMENT) Dates.today() else null)
        update { s -> s.copy(records = s.records + r) }
        return r
    }

    fun save(r: Rec) = update { s ->
        val x = r.copy(updated = now())
        val i = s.records.indexOfFirst { it.id == r.id }
        s.copy(records = if (i >= 0) s.records.toMutableList().also { it[i] = x } else s.records + x)
    }

    /** Deletes a record, its links from other records, and its files. */
    fun delete(id: String) {
        val r = get(id) ?: return
        r.files.forEach { File(getApplication<Application>().filesDir, it.path).delete() }
        update { s ->
            s.copy(records = s.records.filter { it.id != id }.map { o ->
                if (id in o.links) o.copy(links = o.links - id) else o
            })
        }
    }

    fun link(a: String, b: String) {
        if (a == b) return
        update { s ->
            s.copy(records = s.records.map { r ->
                when (r.id) {
                    a -> if (b in r.links) r else r.copy(links = r.links + b, updated = now())
                    b -> if (a in r.links) r else r.copy(links = r.links + a, updated = now())
                    else -> r
                }
            })
        }
    }

    fun unlink(a: String, b: String) = update { s ->
        s.copy(records = s.records.map { r ->
            when (r.id) {
                a -> r.copy(links = r.links - b)
                b -> r.copy(links = r.links - a)
                else -> r
            }
        })
    }

    /**
     * Records a payment under a contract: creates a paid payment linked to it,
     * with the contract's usual amount, and moves the contract's next payment date forward.
     */
    fun recordPayment(contractId: String): Rec? {
        val c = get(contractId) ?: return null
        val periodDate = Dates.parse(c.dueDate) ?: java.time.LocalDate.now()
        val p = Rec(
            id = UUID.randomUUID().toString(),
            kind = Kind.PAYMENT,
            title = "Оплата: " + Logic.displayTitle(c),
            category = c.category,
            date = Dates.today(),
            amountKop = c.amountKop,
            counterparty = c.counterparty,
            number = c.number,
            period = Dates.monthPeriod(periodDate),
            paid = true,
            links = listOf(c.id),
            created = now(),
            updated = now(),
        )
        update { s ->
            s.copy(records = s.records.map { r ->
                if (r.id == c.id) r.copy(links = r.links + p.id, dueDate = Logic.nextDue(r.dueDate, r.repeat), updated = now()) else r
            } + p)
        }
        return p
    }

    fun addCategory(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        update { s -> if (n in s.categories) s else s.copy(categories = s.categories + n) }
    }

    fun renameCategory(old: String, new: String) {
        val n = new.trim()
        if (n.isEmpty() || n == old) return
        update { s ->
            s.copy(
                categories = s.categories.map { if (it == old) n else it }.distinct(),
                records = s.records.map { if (it.category == old) it.copy(category = n) else it },
            )
        }
    }

    fun deleteCategory(name: String) = update { s ->
        s.copy(categories = s.categories - name, records = s.records.map { if (it.category == name) it.copy(category = "") else it })
    }

    // ----- places -----
    fun addPlace(parentId: String?, kind: PlaceKind): Place {
        val s = _store.value
        val code = Logic.nextCode(s, parentId, kind)
        val p = Place(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            kind = kind,
            code = if (kind == PlaceKind.ROOM) "" else code,
            name = if (kind == PlaceKind.ROOM) "Моя комната" else "${kind.ru} №$code",
        )
        update { st -> st.copy(places = st.places + p) }
        return p
    }

    fun savePlace(p: Place) = update { s -> s.copy(places = s.places.map { if (it.id == p.id) p else it }) }

    /** Deletes a place; what was inside moves up to its parent. */
    fun deletePlace(id: String) = update { s ->
        val p = s.places.firstOrNull { it.id == id } ?: return@update s
        s.copy(
            places = s.places.filter { it.id != id }.map { if (it.parentId == id) it.copy(parentId = p.parentId) else it },
            records = s.records.map { if (it.placeId == id) it.copy(placeId = p.parentId) else it },
        )
    }

    fun setPlace(recId: String, placeId: String?) = update { s ->
        s.copy(records = s.records.map { if (it.id == recId) it.copy(placeId = placeId, updated = now()) else it })
    }

    fun setSettings(x: Settings) = update { s -> s.copy(settings = x) }
    fun replaceAll(s: Store) = update { s }
}
