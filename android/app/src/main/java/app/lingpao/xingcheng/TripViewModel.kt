package app.lingpao.xingcheng

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUi(
    val loading: Boolean = false,
    val error: String? = null,
    val summary: Summary? = null,
    val trips: List<TripRow> = emptyList(),
)

data class DetailUi(
    val tripId: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val detail: TripDetail? = null,
    val track: Track? = null,
)

class TripViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = TripRepository(app)
    private val _baseUrl = MutableStateFlow(repo.baseUrl())
    val baseUrl: StateFlow<String> = _baseUrl

    private val _home = MutableStateFlow(HomeUi(loading = true))
    val home: StateFlow<HomeUi> = _home

    private val _detail = MutableStateFlow(DetailUi())
    val detail: StateFlow<DetailUi> = _detail

    private var homeJob: Job? = null
    private var detailJob: Job? = null

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _home.value = _home.value.copy(loading = true, error = null)
            try {
                val loaded = withContext(Dispatchers.IO) {
                    repo.summary(refresh = true) to repo.trips(refresh = true)
                }
                _home.value = HomeUi(loading = false, summary = loaded.first, trips = loaded.second)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _home.value = _home.value.copy(loading = false, error = error.message ?: "加载失败")
            }
        }
    }

    fun loadDetail(id: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detail.value = DetailUi(tripId = id, loading = true)
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val detail = repo.trip(id)
                    val track = if (detail.hasTrack) repo.track() else null
                    detail to track
                }
                _detail.value = DetailUi(
                    tripId = id,
                    detail = loaded.first,
                    track = loaded.second,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _detail.value = DetailUi(tripId = id, error = error.message ?: "加载失败")
            }
        }
    }

    fun saveBaseUrl(raw: String) {
        val normalized = TripRepository.normalizeBaseUrl(raw)
        repo.saveBaseUrl(normalized)
        _baseUrl.value = normalized
    }
}
