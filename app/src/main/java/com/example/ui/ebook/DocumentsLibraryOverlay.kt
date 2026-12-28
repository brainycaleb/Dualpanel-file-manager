package com.example.ui.ebook

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.ebook.AnnotationEngine
import com.example.data.ebook.BookFormat
import com.example.data.ebook.BookRecord
import com.example.data.ebook.BookShelf
import com.example.data.ebook.BookSortBy
import com.example.data.ebook.LibraryEngine
import com.example.data.ebook.ReadingEngine
import com.example.data.ebook.ReadingStatus
import com.example.data.ebook.SyncEngine
import com.example.ui.components.PaneVaultBrowserMode
import com.example.ui.components.PaneVaultFileBrowserDialog
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentsLibraryOverlay(
    libraryEngine: LibraryEngine,
    readingEngine: ReadingEngine,
    annotationEngine: AnnotationEngine,
    syncEngine: SyncEngine,
    onOpenBook: (BookRecord, Int) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val style = LocalPaneVaultStyle.current

    val books by libraryEngine.books.collectAsStateWithLifecycle()
    val shelves by libraryEngine.shelves.collectAsStateWithLifecycle()
    val isScanning by libraryEngine.isScanning.collectAsStateWithLifecycle()
    val readingStates by readingEngine.readingStates.collectAsStateWithLifecycle()
    val highlights by annotationEngine.highlights.collectAsStateWithLifecycle()
    val bookmarks by annotationEngine.bookmarks.collectAsStateWithLifecycle()
    val notes by annotationEngine.notes.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf(BookSortBy.RECENT) }
    var filterFormat by remember { mutableStateOf<BookFormat?>(null) }
    var activeShelfId by remember { mutableStateOf<String?>(null) }
    var showCreateShelfDialog by remember { mutableStateOf(false) }
    var showBookPicker by remember { mutableStateOf(false) }
    var showRestorePicker by remember { mutableStateOf(false) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }
    var assignShelfBook by remember { mutableStateOf<BookRecord?>(null) }
    var backups by remember { mutableStateOf<List<File>>(emptyList()) }

    BackHandler(onBack = {
        if (activeShelfId != null) activeShelfId = null else onClose()
    })

    LaunchedEffect(Unit) {
        libraryEngine.ensureLoaded()
        readingEngine.ensureLoaded()
        annotationEngine.ensureLoaded()
        backups = syncEngine.listLocalBackups()
        if (books.isEmpty()) {
            libraryEngine.scanDeviceLibrary()
        }
    }

    val filteredBooks = remember(books, search, sortBy, filterFormat, activeShelfId, readingStates, selectedTab) {
        var list = books
        if (selectedTab == 1) {
            list = list.filter { b ->
                val st = readingStates[b.id]
                st != null && (st.status == ReadingStatus.READING || st.status == ReadingStatus.FINISHED)
            }
        }
        if (activeShelfId != null) list = list.filter { activeShelfId in it.shelfIds }
        if (filterFormat != null) list = list.filter { it.format == filterFormat }
        if (search.isNotBlank()) {
            list = list.filter {
                it.title.contains(search, true) ||
                    it.author.contains(search, true) ||
                    it.format.label.contains(search, true)
            }
        }
        when (sortBy) {
            BookSortBy.RECENT -> list.sortedByDescending { maxOf(it.lastOpenedMillis, readingStates[it.id]?.lastReadMillis ?: 0L, it.addedMillis) }
            BookSortBy.TITLE -> list.sortedBy { it.title.lowercase() }
            BookSortBy.AUTHOR -> list.sortedBy { it.author.lowercase() }
            BookSortBy.PROGRESS -> list.sortedByDescending { readingStates[it.id]?.progressPercent ?: 0f }
            BookSortBy.FORMAT -> list.sortedBy { it.format.label }
            BookSortBy.ADDED -> list.sortedByDescending { it.addedMillis }
        }
    }

    val accent = MaterialTheme.colorScheme.primary
    val chromeColor = MaterialTheme.colorScheme.surface.copy(alpha = style.chromeAlpha)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ThemedWallpaperBackdrop(style = style)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Surface(
                color = chromeColor,
                tonalElevation = if (style.isGlassEnabled) 0.dp else 2.dp,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("docs_lib_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Documents & eBooks",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${books.size} books • ${bookmarks.size} bookmarks • ${highlights.size} highlights",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { showBookPicker = true }, modifier = Modifier.testTag("docs_import_book_btn")) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Import book or PDF", tint = accent)
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val count = libraryEngine.scanDeviceLibrary()
                                onNotify("Indexed $count book(s) & documents", false)
                            }
                        },
                        enabled = !isScanning
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Scan device library", tint = accent)
                        }
                    }
                }
            }

            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp,
                containerColor = chromeColor,
                contentColor = accent,
                indicator = {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(selectedTab),
                        color = accent
                    )
                }
            ) {
                listOf("Library", "Reading", "Shelves", "Notes", "Sync").forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            if (idx != 2) activeShelfId = null
                        },
                        text = { Text(label, maxLines = 1, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) }
                    )
                }
            }

            if (selectedTab == 0 || selectedTab == 1) {
                // Search bar + Format/Sort chips
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (style.isGlassEnabled) 0.65f else 1f),
                    shape = RoundedCornerShape(style.cornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (search.isEmpty()) {
                                Text("Search title, author, format…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterFormat == null,
                        onClick = { filterFormat = null },
                        label = { Text("All", style = MaterialTheme.typography.labelSmall) }
                    )
                    listOf(BookFormat.EPUB, BookFormat.PDF, BookFormat.FB2, BookFormat.CBZ, BookFormat.MOBI).forEach { fmt ->
                        FilterChip(
                            selected = filterFormat == fmt,
                            onClick = { filterFormat = if (filterFormat == fmt) null else fmt },
                            label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    BookSortBy.entries.forEach { s ->
                        FilterChip(
                            selected = sortBy == s,
                            onClick = { sortBy = s },
                            label = { Text(s.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0, 1 -> {
                        if (filteredBooks.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = accent.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        if (selectedTab == 1) "No active reads yet" else "Your library is empty",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Tap the folder icon to open any EPUB, PDF, FB2, CBZ, MOBI, Markdown, or TXT file.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(onClick = { showBookPicker = true }) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Document / Book")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredBooks, key = { it.id }) { book ->
                                    val st = readingStates[book.id]
                                    BookLibraryCard(
                                        book = book,
                                        progressPercent = st?.progressPercent ?: 0f,
                                        status = st?.status ?: ReadingStatus.UNREAD,
                                        cardColor = cardColor,
                                        onOpen = { onOpenBook(book, st?.globalPage ?: -1) },
                                        onToggleFav = { scope.launch { libraryEngine.toggleFavorite(book.id) } },
                                        onAssignShelf = { assignShelfBook = book },
                                        onRemove = { scope.launch { libraryEngine.removeBook(book.id) } }
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        // Shelves tab
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeShelfId != null) {
                                    OutlinedButton(onClick = { activeShelfId = null }) { Text("All Shelves") }
                                }
                                Button(
                                    onClick = { showCreateShelfDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("New Shelf")
                                }
                            }
                            if (activeShelfId != null) {
                                LazyColumn(
                                    contentPadding = PaddingValues(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(filteredBooks, key = { it.id }) { book ->
                                        val st = readingStates[book.id]
                                        BookLibraryCard(
                                            book = book,
                                            progressPercent = st?.progressPercent ?: 0f,
                                            status = st?.status ?: ReadingStatus.UNREAD,
                                            cardColor = cardColor,
                                            onOpen = { onOpenBook(book, st?.globalPage ?: -1) },
                                            onToggleFav = { scope.launch { libraryEngine.toggleFavorite(book.id) } },
                                            onAssignShelf = { assignShelfBook = book },
                                            onRemove = { scope.launch { libraryEngine.toggleBookOnShelf(book.id, activeShelfId!!) } }
                                        )
                                    }
                                }
                            } else if (shelves.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Create shelves to organize novels, textbooks, PDFs, and comics.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(shelves, key = { it.id }) { shelf ->
                                        val count = books.count { shelf.id in it.shelfIds }
                                        Surface(
                                            color = cardColor,
                                            shape = RoundedCornerShape(style.cornerRadius),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(style.cornerRadius))
                                                .clickable { activeShelfId = shelf.id }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(shelf.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                                    Text("$count book(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                IconButton(onClick = { scope.launch { libraryEngine.deleteShelf(shelf.id) } }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete shelf", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // Notes, Highlights & Bookmarks tab
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (bookmarks.isEmpty() && highlights.isEmpty() && notes.isEmpty()) {
                                item {
                                    Text(
                                        "No bookmarks, highlights, or notes saved yet. Open any book to start annotating.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                            if (bookmarks.isNotEmpty()) {
                                item { Text("Bookmarks (${bookmarks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent) }
                                items(bookmarks, key = { it.id }) { bm ->
                                    val book = books.firstOrNull { it.id == bm.bookId }
                                    Surface(
                                        color = cardColor,
                                        shape = RoundedCornerShape(style.cornerRadius),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { if (book != null) onOpenBook(book, bm.globalPage) }
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = accent)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(bm.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text(book?.title ?: "Book", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(onClick = { scope.launch { annotationEngine.deleteBookmark(bm.id) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            if (highlights.isNotEmpty()) {
                                item { Text("Highlights (${highlights.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent) }
                                items(highlights, key = { it.id }) { h ->
                                    val book = books.firstOrNull { it.id == h.bookId }
                                    Surface(
                                        color = androidx.compose.ui.graphics.Color(h.color.hex).copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(style.cornerRadius),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { if (book != null) onOpenBook(book, h.pageIndex) }
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Rounded.FormatQuote, contentDescription = null, tint = accent)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(h.excerpt, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                                Text("${book?.title ?: "Book"} • Ch. ${h.chapterIndex + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(onClick = { scope.launch { annotationEngine.deleteHighlight(h.id) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete highlight", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            if (notes.isNotEmpty()) {
                                item { Text("Notes (${notes.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent) }
                                items(notes, key = { it.id }) { n ->
                                    val book = books.firstOrNull { it.id == n.bookId }
                                    Surface(
                                        color = cardColor,
                                        shape = RoundedCornerShape(style.cornerRadius),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Rounded.Description, contentDescription = null, tint = accent)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(n.noteText, style = MaterialTheme.typography.bodyMedium)
                                                if (n.excerpt.isNotBlank()) {
                                                    Text("\"${n.excerpt}\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                                }
                                                Text(book?.title ?: "Book", style = MaterialTheme.typography.labelSmall, color = accent)
                                            }
                                            IconButton(onClick = { scope.launch { annotationEngine.deleteNote(n.id) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete note", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        // Sync & Backup ZIP Engine tab
                        val df = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Surface(
                                    color = cardColor,
                                    shape = RoundedCornerShape(style.cornerRadius),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Synchronisation Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Back up your reading settings, library index, shelves, reading progress, bookmarks, highlights, and notes into a portable SHA-256 verified ZIP archive.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        syncEngine.createBackupZip().fold(
                                                            onSuccess = { f ->
                                                                backups = syncEngine.listLocalBackups()
                                                                onNotify("Backup saved: ${f.name}", false)
                                                            },
                                                            onFailure = { onNotify(it.message ?: "Backup failed", true) }
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).testTag("docs_backup_zip_btn")
                                            ) {
                                                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Backup ZIP")
                                            }
                                            OutlinedButton(
                                                onClick = { showRestorePicker = true },
                                                modifier = Modifier.weight(1f).testTag("docs_restore_zip_btn")
                                            ) {
                                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Restore ZIP")
                                            }
                                        }
                                    }
                                }
                            }
                            if (backups.isNotEmpty()) {
                                item {
                                    Text("Saved Backups (${backups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent)
                                }
                                items(backups, key = { it.absolutePath }) { file ->
                                    Surface(
                                        color = cardColor,
                                        shape = RoundedCornerShape(style.cornerRadius),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = accent)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${FileClassifier.formatBytes(file.length())} • ${df.format(Date(file.lastModified()))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(onClick = { pendingRestoreFile = file }) {
                                                Text("Restore")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateShelfDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateShelfDialog = false },
            title = { Text("Create Shelf") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Shelf name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            libraryEngine.createShelf(name)
                            showCreateShelfDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateShelfDialog = false }) { Text("Cancel") } }
        )
    }

    assignShelfBook?.let { book ->
        AlertDialog(
            onDismissRequest = { assignShelfBook = null },
            title = { Text("Add to Shelf") },
            text = {
                if (shelves.isEmpty()) {
                    Text("Create a shelf first in the Shelves tab.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        shelves.forEach { shelf ->
                            val selected = shelf.id in book.shelfIds
                            FilterChip(
                                selected = selected,
                                onClick = { scope.launch { libraryEngine.toggleBookOnShelf(book.id, shelf.id) } },
                                label = { Text(shelf.name) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assignShelfBook = null }) { Text("Done") } }
        )
    }

    if (showBookPicker) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Open Book / Document",
            extensionFilter = listOf("epub", "pdf", "fb2", "cbz", "mobi", "azw", "azw3", "txt", "md", "markdown", "html", "htm"),
            filterLabel = "Books & Docs",
            onFilesSelected = { nodes ->
                val node = nodes.firstOrNull()
                showBookPicker = false
                if (node != null) {
                    scope.launch {
                        val rec = libraryEngine.indexNode(node)
                        onOpenBook(rec, readingEngine.getReadingState(rec.id)?.globalPage ?: -1)
                    }
                }
            },
            onDismiss = { showBookPicker = false }
        )
    }

    if (showRestorePicker) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Select Backup ZIP File",
            extensionFilter = listOf("zip"),
            filterLabel = "Backup ZIP",
            onFilesSelected = { nodes ->
                val node = nodes.firstOrNull()
                showRestorePicker = false
                if (node != null) {
                    pendingRestoreFile = File(node.path)
                }
            },
            onDismiss = { showRestorePicker = false }
        )
    }

    pendingRestoreFile?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingRestoreFile = null },
            title = { Text("Restore Backup ZIP") },
            text = { Text("Restore from ${file.name}? Choose Merge to keep newer local progress, or Overwrite to replace everything.") },
            confirmButton = {
                Button(onClick = {
                    val target = file
                    pendingRestoreFile = null
                    scope.launch {
                        syncEngine.restoreFromBackupZip(target, merge = true).fold(
                            onSuccess = { s ->
                                onNotify("Restored ${s.booksRestored} books, ${s.bookmarksRestored} bookmarks, ${s.highlightsRestored} highlights", false)
                            },
                            onFailure = { onNotify(it.message ?: "Restore failed", true) }
                        )
                    }
                }) { Text("Merge") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val target = file
                        pendingRestoreFile = null
                        scope.launch {
                            syncEngine.restoreFromBackupZip(target, merge = false).fold(
                                onSuccess = { s ->
                                    onNotify("Overwrote library with ${s.booksRestored} books", false)
                                },
                                onFailure = { onNotify(it.message ?: "Restore failed", true) }
                            )
                        }
                    }) { Text("Overwrite") }
                    TextButton(onClick = { pendingRestoreFile = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun BookLibraryCard(
    book: BookRecord,
    progressPercent: Float,
    status: ReadingStatus,
    cardColor: androidx.compose.ui.graphics.Color,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    onAssignShelf: () -> Unit,
    onRemove: () -> Unit
) {
    val style = LocalPaneVaultStyle.current
    val accent = MaterialTheme.colorScheme.primary
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        color = cardColor,
        shape = RoundedCornerShape(style.cornerRadius),
        border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(style.cornerRadius))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(width = 48.dp, height = 66.dp)
            ) {
                if (book.coverPath.isNotBlank() && File(book.coverPath).exists()) {
                    AsyncImage(
                        model = File(book.coverPath),
                        contentDescription = book.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(book.format.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        book.author.takeIf { it.isNotBlank() },
                        book.format.label,
                        status.takeIf { it != ReadingStatus.UNREAD }?.label
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (progressPercent > 0f) {
                    LinearProgressIndicator(
                        progress = { progressPercent.coerceIn(0f, 1f) },
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                    Text(
                        "${(progressPercent * 100).toInt()}% read",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
            }
            IconButton(onClick = onToggleFav) {
                Icon(
                    if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (book.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Book actions", modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("Add to Shelf") }, onClick = { showMenu = false; onAssignShelf() })
                    DropdownMenuItem(text = { Text("Remove from Index", color = MaterialTheme.colorScheme.error) }, onClick = { showMenu = false; onRemove() })
                }
            }
        }
    }
}
