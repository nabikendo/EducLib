package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import com.example.glass.glassSource
import com.example.glass.rememberGlassState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BookEntity
import com.example.ui.theme.*
import java.util.*

@Composable
fun LibraryApp(viewModel: LibraryViewModel, shortcut: String? = null, onShortcutDone: () -> Unit = {}) {
    MyApplicationTheme {
        AppKeyboardHost {
        // Guarda o que estava aberto: bloquear no meio de um cadastro não pode apagar o que foi digitado.
        val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        if (com.example.security.AppLock.locked) {
            LockScreen()
        } else if (com.example.security.DeskMode.active) {
            // Nem novidades nem aviso de versão nova: o monitor não decide sobre o app.
            DeskModePage(viewModel)
        } else saved.SaveableStateProvider("app") {
            // Boas-vindas só na instalação nova (quem já usava não vê): 3 telas, puláveis.
            val context = androidx.compose.ui.platform.LocalContext.current
            var onboardingDone by rememberSaveable { mutableStateOf(AppPrefs.onboardingSeen) }
            if (!onboardingDone) {
                if (WhatsNew.isFreshInstall(context)) {
                    OnboardingDialog(onDone = {
                        AppPrefs.markOnboardingSeen(context)
                        onboardingDone = true
                    })
                } else {
                    LaunchedEffect(Unit) {
                        AppPrefs.markOnboardingSeen(context)
                        onboardingDone = true
                    }
                }
            }
            // Primeiro as novidades da versão que acabou de ser instalada; só depois o aviso de versão nova,
            // para as duas janelas nunca abrirem uma em cima da outra.
            var newsDone by rememberSaveable { mutableStateOf(false) }
            if (onboardingDone) {
                if (!newsDone) WhatsNewPrompt(onDone = { newsDone = true }) else AppUpdatePrompt()
            }
            MainLibraryAppContent(viewModel, shortcut, onShortcutDone)
            if (newsDone) ReadyReservationsPrompt(viewModel)
        }
        }
    }
}

@Composable
fun MainLibraryAppContent(viewModel: LibraryViewModel, shortcut: String? = null, onShortcutDone: () -> Unit = {}) {
    var selectedTab by rememberSaveable { mutableStateOf(0) } // 0 = Catalog/Acervo, 1 = Circulation/Empréstimos, 2 = Borrowers, 3 = Configurations
    var isAddingBookRoute by rememberSaveable { mutableStateOf(false) }
    var bookToEditId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isShelvesRoute by rememberSaveable { mutableStateOf(false) }
    // Procura no acervo todo: a busca do Acervo pode estar escondendo o livro aberto por outra tela.
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()
    val bookToEdit = allBooks.firstOrNull { it.id == bookToEditId }

    LaunchedEffect(selectedTab) {
        if (selectedTab !in 0..3) selectedTab = 0
    }

    BackHandler(enabled = isAddingBookRoute || bookToEditId != null) {
        isAddingBookRoute = false
        bookToEditId = null
    }

    val scrollTitle = remember { ScrollTitle() }
    var quickLend by rememberSaveable { mutableStateOf(false) }
    var quickReturn by rememberSaveable { mutableStateOf(false) }
    if (quickLend) LendDialog(viewModel) { quickLend = false }
    if (quickReturn) ReturnDialog(viewModel) { quickReturn = false }
    val glass = rememberGlassState()
    val pageTint = remember { PageTint() }
    val goToTab: (Int) -> Unit = { tab ->
        selectedTab = tab
        isAddingBookRoute = false
        bookToEditId = null
        isShelvesRoute = false
    }
    // Atalho do ícone: emprestar/devolver abre o diálogo; buscar abre a busca global.
    LaunchedEffect(shortcut) {
        when (shortcut) {
            SHORTCUT_LEND -> { goToTab(1); quickLend = true }
            SHORTCUT_RETURN -> { goToTab(1); quickReturn = true }
            SHORTCUT_SEARCH -> GlobalSearch.open = true
            else -> return@LaunchedEffect
        }
        onShortcutDone()
    }
    if (GlobalSearch.open) {
        GlobalSearchDialog(
            viewModel = viewModel,
            onBook = { book ->
                GlobalSearch.open = false
                goToTab(0)
                bookToEditId = book.id
            },
            onBorrower = { borrower ->
                GlobalSearch.open = false
                viewModel.searchBorrowers(borrower.name)
                goToTab(2)
            },
            onSettings = {
                GlobalSearch.open = false
                goToTab(3)
            },
            onDismiss = { GlobalSearch.open = false }
        )
    }
    val showingForm = isAddingBookRoute || bookToEditId != null || isShelvesRoute
    LaunchedEffect(viewModel.bookForm) { viewModel.bookForm?.let { form -> if (form.bookId != null) bookToEditId = form.bookId else isAddingBookRoute = true } }
    LaunchedEffect(showingForm) { if (!showingForm) viewModel.bookForm = null }
    if (viewModel.checkingBooks && !showingForm && viewModel.bookForm == null) BooksToCheckDialog(viewModel)
    val currentScreen by rememberUpdatedState<@Composable () -> Unit> {
        RenderScreen(
            selectedTab = selectedTab,
            isAdding = isAddingBookRoute,
            editingBookId = bookToEditId,
            editingBook = bookToEdit,
            isShelves = isShelvesRoute,
            viewModel = viewModel,
            onAddBookRoute = { isAddingBookRoute = true },
            onEditBookRoute = { bookToEditId = it.id },
            onOpenShelves = { isShelvesRoute = true },
            onBack = {
                if (isAddingBookRoute || bookToEditId != null) { isAddingBookRoute = false; bookToEditId = null } else isShelvesRoute = false
            }
        )
    }

    // A mesma tela muda de lugar entre os layouts (vidro, Expressive, celular, tablet) sem perder o que
    // estava aberto, a rolagem ou o que foi digitado.
    val screen = remember { movableContentOf { sideMenu: Boolean -> CompositionLocalProvider(LocalScrollTitle provides scrollTitle, LocalPageTint provides pageTint, LocalSideMenu provides sideMenu) { currentScreen() } } }

    val expressive = com.example.ui.theme.Appearance.style == com.example.ui.theme.AppStyle.EXPRESSIVE

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ThemeBackground)) {
        val isTablet = maxWidth > 600.dp
        val isWideTablet = maxWidth >= 900.dp
        // No tablet a barra fica embaixo, como no celular, ou ao lado, conforme a escolha em Ajustes.
        val sideMenu = isTablet && menuGoesAside()

        if (expressive) {
            // Material 3 Expressive: barra inferior ou trilho ao lado, superfícies opacas.
            if (sideMenu) {
                Row(modifier = Modifier.fillMaxSize().pageTint(pageTint).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    ExpressiveRail(
                        expanded = isWideTablet,
                        selectedTab = if (showingForm) 0 else selectedTab,
                        onSelect = goToTab,
                        onAddBook = { goToTab(0); isAddingBookRoute = true }
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { screen(true) }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize().pageTint(pageTint)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .aboveTheBar(isTablet, if (showingForm) 0.dp else ExpressiveBarHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                    ) {
                        screen(false)
                        if (!showingForm && selectedTab == 0) {
                            DeskFabMenu({ goToTab(0); isAddingBookRoute = true }, { quickLend = true }, { quickReturn = true }, Modifier.align(Alignment.BottomEnd).padding(end = scrollTitle.sidePanel))
                        }
                    }
                    if (!showingForm) {
                        val letter = androidx.compose.ui.platform.LocalDensity.current.fontScale
                        ExpressiveTabBar(selectedTab = selectedTab, onSelect = goToTab, wide = isTablet && this@BoxWithConstraints.maxWidth >= 600.dp * letter)
                    }
                }
            }
        } else if (sideMenu) {
            // O conteúdo ocupa a tela toda, com margem para a barra lateral; a barra é vidro e
            // flutua por cima, sobre um fundo de luz suave que aparece desfocado através dela.
            val sidebarWidth = if (isWideTablet) 228.dp else 200.dp
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassSource(glass)
                        .background(ThemeBackground)
                        .pageTint(pageTint)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = sidebarWidth + 12.dp)
                ) { screen(true) }
                if (!showingForm) TopEdge(glass, scrollTitle, Modifier.align(Alignment.TopCenter).padding(end = scrollTitle.sidePanel), pageTint.color)
                GlassSidebar(
                    glass = glass,
                    selectedTab = if (showingForm) 0 else selectedTab,
                    onSelect = goToTab,
                    width = sidebarWidth,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(12.dp)
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassSource(glass)
                        .background(ThemeBackground)
                        .pageTint(pageTint)
                        .aboveTheBar(isTablet)
                ) { screen(false) }
                if (!showingForm) {
                    TopEdge(glass, scrollTitle, Modifier.align(Alignment.TopCenter).padding(end = scrollTitle.sidePanel), pageTint.color)
                    // No tablet a barra não se estica: fica no meio da lista, e dá lugar à ficha aberta ao lado.
                    val still = AppPrefs.motionReduced(androidx.compose.ui.platform.LocalContext.current)
                    val panel by androidx.compose.animation.core.animateDpAsState(
                        scrollTitle.sidePanel,
                        if (still) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(com.example.ui.ipad.IpadMotion.PanelMillis),
                        label = "barra ao lado da ficha"
                    )
                    val bar = if (isTablet) (this@BoxWithConstraints.maxWidth - panel - AddButtonRoom * 2).coerceIn(320.dp, 560.dp) else null
                    Box(Modifier.fillMaxSize().padding(end = panel)) {
                        AddBookDrop(glass, visible = selectedTab == 0, bar = bar) { isAddingBookRoute = true }
                        GlassTabBar(
                            glass = glass,
                            selectedTab = selectedTab,
                            onSelect = goToTab,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(vertical = 10.dp)
                                .then(if (bar != null) Modifier.width(bar) else Modifier.padding(horizontal = 10.dp))
                        )
                    }
                }
            }
        }
        ScrollTitleBar(
            scrollTitle, glass,
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = if (!sideMenu) 0.dp else if (isWideTablet) 228.dp else 200.dp, top = 8.dp, end = scrollTitle.sidePanel)
        )
        UndoBar(
            viewModel, glass,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = if (sideMenu) 220.dp else 0.dp, end = if (sideMenu) 0.dp else scrollTitle.sidePanel, bottom = if (sideMenu) 20.dp else 94.dp)
        )
    }
}

private data class AppScreenRoute(
    val selectedTab: Int,
    val isAdding: Boolean,
    val editingBookId: Int?,
    val editingBook: BookEntity?,
    val isShelves: Boolean
)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun RenderScreen(
    selectedTab: Int,
    isAdding: Boolean,
    editingBookId: Int?,
    editingBook: BookEntity?,
    viewModel: LibraryViewModel,
    onAddBookRoute: () -> Unit,
    onEditBookRoute: (BookEntity) -> Unit,
    onBack: () -> Unit,
    isShelves: Boolean = false,
    onOpenShelves: () -> Unit = {}
) {
    val route = remember(selectedTab, isAdding, editingBookId, editingBook, isShelves) {
        AppScreenRoute(selectedTab, isAdding, editingBookId, editingBook, isShelves)
    }

    val motionContext = androidx.compose.ui.platform.LocalContext.current
    val expressiveMotion = isExpressive && !AppPrefs.motionReduced(motionContext)
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    AnimatedContent(
        targetState = route,
        transitionSpec = {
            when {
                AppPrefs.motionReduced(motionContext) ->
                    fadeIn(animationSpec = tween(durationMillis = 1)) togetherWith fadeOut(animationSpec = tween(durationMillis = 1))
                expressiveMotion -> (fadeIn(tween(180)) + androidx.compose.animation.scaleIn(spatial, initialScale = 0.94f)) togetherWith fadeOut(tween(110))
                else -> fadeIn(animationSpec = tween(durationMillis = 180)) togetherWith fadeOut(animationSpec = tween(durationMillis = 140))
            }
        },
        label = "educLib_screen_transition",
        // Uma capa que chega durante a edição muda o livro, e não a tela: sem isto a ficha recomeçaria, e o que já foi escrito sumiria.
        contentKey = { it.copy(editingBook = null) to (it.editingBook != null) }
    ) { targetRoute ->
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                targetRoute.isAdding -> {
                    AddEditBookScreen(bookToEdit = null, viewModel = viewModel, onBack = onBack)
                }
                targetRoute.editingBookId != null -> {
                    val book = targetRoute.editingBook
                    if (book != null) {
                        AddEditBookScreen(bookToEdit = book, viewModel = viewModel, onBack = onBack)
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EducLoading(size = 40.dp)
                        }
                    }
                }
                // Depois do formulário: um livro aberto a partir das estantes volta para elas.
                targetRoute.isShelves -> {
                    ShelvesScreen(viewModel = viewModel, onEditBook = onEditBookRoute, onBack = onBack)
                }
                else -> {
                    when (targetRoute.selectedTab) {
                        0 -> CatalogTab(viewModel, onAddBookRoute, onEditBookRoute, onOpenShelves)
                        1 -> LoansTab(viewModel)
                        2 -> BorrowersTab(viewModel)
                        3 -> SettingsTab(viewModel)
                        else -> CatalogTab(viewModel, onAddBookRoute, onEditBookRoute, onOpenShelves)
                    }
                }
            }
        }
    }
}
