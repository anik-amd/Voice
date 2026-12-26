package voice.features.bookmark

import androidx.datastore.core.DataStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import voice.core.datastore.VoiceDataStoreFactory

@SingleIn(AppScope::class)
internal class BookmarkSortStore(store: DataStore<BookmarkSort>) :
  DataStore<BookmarkSort> by store {

  @Inject
  constructor(
    factory: VoiceDataStoreFactory,
  ) : this(
    factory.create(
      serializer = BookmarkSort.serializer(),
      fileName = "bookmarkSort",
      defaultValue = BookmarkSort.Recent,
    ),
  )
}
