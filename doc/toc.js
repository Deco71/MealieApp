// The book's table of contents: the sidebar, search and checker read this file.
// Every source file matched by doc/book.json "sources" must belong to exactly one page (`src`).
window.BOOK = {
  title: 'MealieApp',
  subtitle: 'maintainer book',
  repo: 'https://github.com/Deco71/MealieApp/blob/master/',
};
window.BOOK_GLOSSARY = window.BOOK_GLOSSARY || [];
window.BOOK_GLOSSARY_FILES = ['glossary/general.js', 'glossary/shared.js', 'glossary/phone.js', 'glossary/watch.js'];
window.BOOK_TOC = [
  { section: 'Start', pages: [
    { href: 'index.html', title: 'Start here' },
    { href: 'overview.html', title: 'Architecture map' },
    { href: 'glossary.html', title: 'Glossary' },
  ] },
  { section: 'Shared: talking to Mealie', pages: [
    { href: 'core/api-client.html', title: 'API client', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/api/MealieClient.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/MealieApiException.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/AppApi.kt', 'shared/src/main/AndroidManifest.xml'] },
    { href: 'core/api-areas.html', title: 'API areas & endpoints', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/api/RecipesApi.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/MealPlansApi.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/ShoppingListsApi.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/IngredientsApi.kt'] },
    { href: 'core/models.html', title: 'Models', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/api/model/Common.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/model/MealPlan.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/model/Recipe.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/api/model/ShoppingList.kt'] },
    { href: 'core/tls.html', title: 'Certificates (TOFU)', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/api/tls/TrustOnFirstUse.kt', 'mobile/src/main/res/xml/network_security_config.xml'] },
  ] },
  { section: 'Shared: logic & drawing', pages: [
    { href: 'core/recipe-draft.html', title: 'Recipe draft', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/recipe/RecipeDraft.kt'] },
    { href: 'core/recipe-view.html', title: 'Recipe display helpers', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/recipe/RecipeView.kt'] },
    { href: 'core/plan-layout.html', title: 'Plan layout', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/plan/PlanLayout.kt'] },
    { href: 'core/markdown.html', title: 'Markdown', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/markdown/Markdown.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/markdown/MarkdownView.kt'] },
    { href: 'core/cooking.html', title: 'Cooking progress', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/cooking/CookingProgress.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/cooking/DataLayerCookingSync.kt'] },
    { href: 'core/shopping.html', title: 'Shopping list logic', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/shopping/ShoppingRepository.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/shopping/ShoppingPeer.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/shopping/ShoppingStorage.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/shopping/ShoppingLayout.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/shopping/ShoppingSyncWorker.kt'] },
    { href: 'core/relay.html', title: 'Relay engine & protocol', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/relay/RelayEngine.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/relay/RelayProtocol.kt'] },
    { href: 'core/theme.html', title: 'Theme & colours', src: ['shared/src/main/java/com/decoapps/mealieapp/shared/theme/Color.kt', 'tools/generate_theme.py', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/theme/Theme.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/theme/Theme.kt'] },
  ] },
  { section: 'Phone app', pages: [
    { href: 'phone/app.html', title: 'App shell & navigation', src: ['mobile/src/main/AndroidManifest.xml', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/MainActivity.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/MealieApplication.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/data/AppContainer.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/data/ServerImageCalls.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/MealieRoot.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/MainNavigation.kt'] },
    { href: 'phone/setup.html', title: 'Setup & session', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/data/SessionStore.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/data/TokenCipher.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/setup/SetupViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/setup/SetupScreen.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/setup/CertificateDialog.kt'] },
    { href: 'phone/planner.html', title: 'Meal planner', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/MealPlannerViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/MealPlannerScreen.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/MealCards.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/PlanDrag.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/DateText.kt'] },
    { href: 'phone/meal-editor.html', title: 'Meal editor & list picker', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/EntryEditor.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/EntryEditorSheet.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/mealplan/ShoppingListPicker.kt'] },
    { href: 'phone/recipe-list.html', title: 'Recipe list', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeListViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeListScreen.kt'] },
    { href: 'phone/recipe-detail.html', title: 'Recipe detail', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeDetailViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeDetailScreen.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/watch/WatchLauncher.kt'] },
    { href: 'phone/recipe-editor.html', title: 'Recipe editor', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeEditorViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeEditorScreen.kt'] },
    { href: 'phone/shopping.html', title: 'Shopping list', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/shopping/ShoppingViewModel.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/shopping/ShoppingScreen.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/shopping/ShoppingDialogs.kt'] },
    { href: 'phone/common.html', title: 'Common UI & errors', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/common/Components.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/common/Errors.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/common/LocalNetwork.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/common/Markdown.kt'] },
    { href: 'phone/relay-service.html', title: 'Relay service', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/relay/WatchRelayService.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/relay/ImageShrinker.kt', 'mobile/src/main/res/values/wear.xml'] },
    { href: 'phone/settings.html', title: 'Settings', src: ['mobile/src/main/java/com/decoapps/mealieapp/mobile/data/SettingsStore.kt', 'mobile/src/main/java/com/decoapps/mealieapp/mobile/ui/settings/SettingsScreen.kt', 'shared/src/main/java/com/decoapps/mealieapp/shared/settings/WatchSettings.kt'] },
  ] },
  { section: 'Watch app', pages: [
    { href: 'watch/app.html', title: 'App shell & phone relay', src: ['wear/src/main/AndroidManifest.xml', 'wear/src/main/java/com/decoapps/mealieapp/wear/MainActivity.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/WearApplication.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/relay/PhoneRelay.kt', 'wear/src/main/res/values/wear.xml'] },
    { href: 'watch/meal-plan.html', title: 'Meal plan', src: ['wear/src/main/java/com/decoapps/mealieapp/wear/ui/mealplan/MealPlanViewModel.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/mealplan/MealPlanScreen.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/mealplan/WatchPlan.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/mealplan/DateText.kt'] },
    { href: 'watch/shopping.html', title: 'Home pages & shopping list', src: ['wear/src/main/java/com/decoapps/mealieapp/wear/ui/home/HomeScreen.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/home/HomePageStore.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/shopping/ShoppingScreen.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/common/RefreshButton.kt'] },
    { href: 'watch/recipe.html', title: 'Recipe pages', src: ['wear/src/main/java/com/decoapps/mealieapp/wear/ui/recipe/RecipeViewModel.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/recipe/RecipeScreen.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/recipe/WatchMarkdown.kt'] },
    { href: 'watch/gestures.html', title: 'Gestures', src: ['wear/src/main/java/com/decoapps/mealieapp/wear/ui/common/SwipeBackBox.kt', 'wear/src/main/java/com/decoapps/mealieapp/wear/ui/recipe/TwoLevelPage.kt'] },
  ] },
  { section: 'Formats', pages: [
    { href: 'formats/relay-v1.html', title: 'Relay messages v1' },
    { href: 'formats/data-layer.html', title: 'Data items, links & storage' },
  ] },
  { section: 'How it works, end to end', pages: [
    { href: 'algorithms/watch-request.html', title: 'A watch request' },
    { href: 'algorithms/cooking-sync.html', title: 'Cooking together' },
    { href: 'algorithms/safe-updates.html', title: 'Updates that lose nothing' },
  ] },
  { section: 'Working on MealieApp', pages: [
    { href: 'work/build.html', title: 'Build & dependencies', src: ['build.gradle.kts', 'settings.gradle.kts', 'gradle/libs.versions.toml', 'mobile/build.gradle.kts', 'shared/build.gradle.kts', 'wear/build.gradle.kts', 'mobile/proguard-rules.pro', 'shared/proguard-rules.pro', 'shared/consumer-rules.pro', 'wear/proguard-rules.pro'] },
    { href: 'work/tests.html', title: 'Tests', src: ['shared/src/test/java/com/decoapps/mealieapp/shared/api/MealieClientTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/api/tls/TrustOnFirstUseTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/markdown/MarkdownTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/plan/PlanLayoutTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/recipe/CookingTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/recipe/RecipeTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/relay/RelayTest.kt', 'shared/src/test/java/com/decoapps/mealieapp/shared/shopping/ShoppingTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/relay/ImageShrinkerTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/relay/RelayFilterTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/data/ServerImagesTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/EntryEditorKeyboardTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/LocalNetworkTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/RecipePagingTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/RecipeScreenshotTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/ScreenshotTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/PlanDragTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/recipe/RecipeEditorViewModelTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/setup/SetupViewModelTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/mealplan/MealPlannerViewModelTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/ShoppingListPickerTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/ShoppingScreenTest.kt', 'mobile/src/test/java/com/decoapps/mealieapp/mobile/ui/SettingsEntryTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/IngredientDrawerTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/LoadingFlagTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/HomeTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/RecipeSwipeBackNavigationTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/RecipeSwipeBackTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/TwoLevelPagePerformanceTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/WatchScreenshotTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/mealplan/WatchPlanTest.kt', 'wear/src/test/java/com/decoapps/mealieapp/wear/ui/mealplan/PlanPhotosTest.kt'] },
    { href: 'work/known-issues.html', title: 'Known issues & gaps' },
  ] },
];
