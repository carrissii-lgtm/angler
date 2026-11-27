package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.CommunityCatchPost
import com.example.data.remote.displayNotes
import com.example.data.remote.isCatchAndRelease
import com.example.ui.AnglerBadge
import com.example.ui.AnglerViewModel
import com.example.ui.PersonalAnalytics
import com.example.ui.UiState
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.components.AnglerScreenHeader
import com.example.ui.components.RigDetailsBlock
import com.example.ui.components.WaterConditionPills
import com.example.ui.components.formatCatchDate
import com.example.ui.components.formatCoords

private enum class CommunitySection(val label: String) {
  FEED("Feed"),
  LEADERBOARD("Ranks"),
  BADGES("Badges"),
}

private data class LeaderboardEntry(
  val anglerName: String,
  val catches: Int,
  val releasedCount: Int,
  val heaviestLbs: Double?,
  val totalLikes: Long,
  val topWaterBody: String,
  val samplePhotoBase64: String? = null,
)

@Composable
fun CommunityScreen(
  viewModel: AnglerViewModel,
  onOpenLogCatch: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val communityState by viewModel.communityState.collectAsStateWithLifecycle()
  val blockedUserIds by viewModel.blockedUserIds.collectAsStateWithLifecycle()
  val analytics by viewModel.analytics.collectAsStateWithLifecycle()
  val waterBodyIntelState by viewModel.waterBodyIntelState.collectAsStateWithLifecycle()
  val isLocationPrivate by viewModel.isLocationPrivate.collectAsStateWithLifecycle()

  val ugcPrefs = remember(context) {
    context.applicationContext.getSharedPreferences("angleriq_ugc_prefs", android.content.Context.MODE_PRIVATE)
  }
  var ugcTermsAccepted by remember {
    mutableStateOf(ugcPrefs.getBoolean("community_terms_accepted", false))
  }
  var showUgcTermsDialog by remember { mutableStateOf(false) }

  var activeSection by remember { mutableStateOf(CommunitySection.FEED) }
  var selectedWaterBody by remember { mutableStateOf("ALL") }
  var depthFilter by remember { mutableStateOf("ALL") }
  var seaweedOnly by remember { mutableStateOf(false) }
  var showSignOutConfirm by remember { mutableStateOf(false) }
  var showDeleteAccountConfirm by remember { mutableStateOf(false) }
  var isDeletingAccount by remember { mutableStateOf(false) }
  var reportTargetPost by remember { mutableStateOf<CommunityCatchPost?>(null) }
  var blockTargetPost by remember { mutableStateOf<CommunityCatchPost?>(null) }
  var isSigningIn by remember { mutableStateOf(false) }
  var signInError by remember { mutableStateOf<String?>(null) }

  val activeIntelLocation = (waterBodyIntelState as? UiState.Success)?.data?.locationName
  val allCommunityPosts =
    remember(communityState, blockedUserIds) {
      (communityState as? UiState.Success)?.data.orEmpty().filter { it.authorId !in blockedUserIds }
    }

  val waterBodyOptions =
    remember(allCommunityPosts, activeIntelLocation) {
      buildList {
        add("ALL")
        if (!activeIntelLocation.isNullOrBlank()) add(activeIntelLocation)
        allCommunityPosts
          .map { it.regionLabel.trim() }
          .filter { it.isNotBlank() }
          .forEach { if (none { existing -> existing.equals(it, ignoreCase = true) }) add(it) }
      }
    }

  val leaderboardEntries =
    remember(allCommunityPosts) {
      allCommunityPosts
        .groupBy { it.anglerName.ifBlank { "Angler" } }
        .map { (name, posts) ->
          LeaderboardEntry(
            anglerName = name,
            catches = posts.size,
            releasedCount = posts.count { it.isCatchAndRelease() },
            heaviestLbs = posts.mapNotNull { it.weightLbs }.maxOrNull(),
            totalLikes = posts.sumOf { it.likesCount },
            topWaterBody =
              posts
                .map { it.regionLabel }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                .orEmpty(),
            samplePhotoBase64 =
              posts
                .sortedByDescending { it.weightLbs ?: 0.0 }
                .firstNotNullOfOrNull { it.photoBase64?.takeIf { b64 -> b64.isNotBlank() } },
          )
        }
        .sortedWith(
          compareByDescending<LeaderboardEntry> { it.catches }
            .thenByDescending { it.heaviestLbs ?: 0.0 }
            .thenByDescending { it.totalLikes }
        )
    }

  val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      if (viewModel.isSignedIn && !isLocationPrivate) {
        ExtendedFloatingActionButton(
          onClick = {
            if (ugcTermsAccepted) onOpenLogCatch() else showUgcTermsDialog = true
          },
          icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
          text = { Text("Share Catch") },
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
          modifier = Modifier.testTag("community_share_btn"),
        )
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding()),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          bottom = 128.dp + navBarBottomPadding,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Spacer(Modifier.statusBarsPadding().height(8.dp))
        AnglerScreenHeader(
          title = "Angler Club",
          subtitle =
            if (isLocationPrivate) "${viewModel.currentUserName} • Zero-Leak Privacy ON"
            else "${viewModel.currentUserName} • Poach-Proof GPS",
          trailing = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Surface(
                color =
                  if (isLocationPrivate) MaterialTheme.colorScheme.tertiaryContainer
                  else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(50),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = if (isLocationPrivate) Icons.Rounded.Lock else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint =
                      if (isLocationPrivate) MaterialTheme.colorScheme.onTertiaryContainer
                      else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    text = if (isLocationPrivate) "Private" else "Blurred",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                      if (isLocationPrivate) MaterialTheme.colorScheme.onTertiaryContainer
                      else MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
              if (viewModel.isSignedIn) {
                IconButton(
                  onClick = { showSignOutConfirm = true },
                  modifier = Modifier.testTag("sign_out_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = "Sign out",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          },
        )
      }

      // Consistent M3 Segmented Switcher: Feed | Ranks | Badges
      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          CommunitySection.entries.forEachIndexed { index, section ->
            SegmentedButton(
              selected = activeSection == section,
              onClick = { activeSection = section },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = CommunitySection.entries.size),
              icon = {
                Icon(
                  imageVector =
                    when (section) {
                      CommunitySection.FEED -> Icons.Rounded.Forum
                      CommunitySection.LEADERBOARD -> Icons.Rounded.Leaderboard
                      CommunitySection.BADGES -> Icons.Rounded.EmojiEvents
                    },
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              modifier = Modifier.testTag("community_tab_${section.name.lowercase()}"),
            ) {
              Text(section.label)
            }
          }
        }
      }

      when (activeSection) {
        CommunitySection.BADGES -> {
          item {
            SustainabilitySummaryCard(analytics = analytics)
          }
          items(analytics.earnedBadges, key = { it.id }) { badge ->
            AchievementBadgeCard(badge = badge)
          }
        }

        CommunitySection.LEADERBOARD -> {
          item {
            PersonalStandingCard(
              anglerName = viewModel.currentUserName,
              analytics = analytics,
            )
          }
          if (!viewModel.isSignedIn) {
            item {
              OptionalGoogleSignInCard(
                title = "Join Live Angler Leaderboard",
                body =
                  "Your personal catch counts, personal bests, and Catch & Release score are tracked locally above. Sign in with Google to compare standings across local water bodies.",
                isSigningIn = isSigningIn,
                signInError = signInError,
                onSignIn = {
                  signInError = null
                  isSigningIn = true
                  onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { isSigningIn = false },
                    onAuthError = { err ->
                      isSigningIn = false
                      signInError = err
                    },
                    scope = scope,
                    onAuthCancelled = { isSigningIn = false },
                  )
                },
              )
            }
          } else if (leaderboardEntries.isEmpty()) {
            item {
              Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "No Community Standings Yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "Share your first fuzz-protected catch report to claim the #1 spot on your water body.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          } else {
            items(leaderboardEntries.indices.toList(), key = { idx -> leaderboardEntries[idx].anglerName }) { idx ->
              LeaderboardRowCard(rank = idx + 1, entry = leaderboardEntries[idx])
            }
          }
        }

        CommunitySection.FEED -> {
          if (!viewModel.isSignedIn) {
            item {
              OptionalGoogleSignInCard(
                title = "Local Vault Active",
                body =
                  "Everything works offline on your device. Sign in with Google only if you want to browse or share blurred catch reports in the live club feed.",
                isSigningIn = isSigningIn,
                signInError = signInError,
                onSignIn = {
                  signInError = null
                  isSigningIn = true
                  onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { isSigningIn = false },
                    onAuthError = { err ->
                      isSigningIn = false
                      signInError = err
                    },
                    scope = scope,
                    onAuthCancelled = { isSigningIn = false },
                  )
                },
              )
            }
          } else {
            // Dynamic Body-of-Water filter strip
            item {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    Icons.Rounded.Water,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "Filter by Body of Water",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  waterBodyOptions.forEach { waterOption ->
                    val label = if (waterOption == "ALL") "All Waters" else waterOption
                    FilterChip(
                      selected = selectedWaterBody.equals(waterOption, ignoreCase = true),
                      onClick = { selectedWaterBody = waterOption },
                      label = { Text(label) },
                      modifier = Modifier.heightIn(min = 48.dp),
                    )
                  }
                }
              }
            }

            item {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilterChip(
                  selected = depthFilter == "ALL",
                  onClick = { depthFilter = "ALL" },
                  label = { Text("All Depths") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                  selected = depthFilter == "DEEP",
                  onClick = { depthFilter = "DEEP" },
                  label = { Text("Deep") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                  selected = depthFilter == "SHALLOW",
                  onClick = { depthFilter = "SHALLOW" },
                  label = { Text("Shallow") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                  selected = seaweedOnly,
                  onClick = { seaweedOnly = !seaweedOnly },
                  label = { Text("Seaweed") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            when (val state = communityState) {
              is UiState.Loading -> {
                item {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    CircularProgressIndicator()
                  }
                }
              }
              is UiState.Error -> {
                item {
                  Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = state.message,
                      color = MaterialTheme.colorScheme.onErrorContainer,
                      modifier = Modifier.padding(14.dp),
                    )
                  }
                }
              }
              is UiState.Success -> {
                val filtered =
                  state.data.filter { post ->
                    val waterOk =
                      selectedWaterBody == "ALL" ||
                        post.regionLabel.contains(selectedWaterBody, ignoreCase = true) ||
                        selectedWaterBody.contains(post.regionLabel, ignoreCase = true)
                    val depthOk =
                      when (depthFilter) {
                        "DEEP" -> post.deepWater
                        "SHALLOW" -> !post.deepWater
                        else -> true
                      }
                    val seaweedOk = !seaweedOnly || post.hasSeaweed
                    waterOk && depthOk && seaweedOk
                  }
                if (filtered.isEmpty()) {
                  item {
                    Card(
                      shape = RoundedCornerShape(20.dp),
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                      border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                      ) {
                        Text(
                          text =
                            if (selectedWaterBody == "ALL") "No Reports Yet"
                            else "No Reports for $selectedWaterBody",
                          style = MaterialTheme.typography.titleLarge,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          text = "Share a verified catch with automatic location fuzzing (unless Private Location Mode is on).",
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isLocationPrivate) {
                          OutlinedButton(
                            onClick = onOpenLogCatch,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.heightIn(min = 48.dp),
                          ) {
                            Text("Share a Catch")
                          }
                        }
                      }
                    }
                  }
                } else {
                  items(filtered, key = { it.id }) { post ->
                    CommunityPostCard(
                      post = post,
                      currentUserId = viewModel.currentUserId,
                      onToggleLike = { viewModel.toggleCommunityLike(post) },
                      onDelete = { viewModel.deleteCommunityPost(post.id) },
                      onReport = { reportTargetPost = post },
                      onBlockAuthor = { blockTargetPost = post },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showSignOutConfirm) {
    AlertDialog(
      onDismissRequest = { showSignOutConfirm = false },
      title = { Text("Account & Sign Out") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("You'll stay signed in automatically unless you sign out here.")
          OutlinedButton(
            onClick = {
              showSignOutConfirm = false
              showDeleteAccountConfirm = true
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().testTag("delete_account_open_btn"),
          ) {
            Text("Delete Account & Cloud Data", color = MaterialTheme.colorScheme.error)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showSignOutConfirm = false
            onSignOut()
          }
        ) {
          Text("Sign Out")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSignOutConfirm = false }) {
          Text("Cancel")
        }
      },
    )
  }

  if (showDeleteAccountConfirm) {
    AlertDialog(
      onDismissRequest = { if (!isDeletingAccount) showDeleteAccountConfirm = false },
      title = { Text("Delete Account Permanently?") },
      text = {
        Text(
          "This permanently deletes your Firebase Auth account, synced catches, waypoints, tacklebox, and community posts. Local on-device data can be cleared in Android Settings."
        )
      },
      confirmButton = {
        Button(
          enabled = !isDeletingAccount,
          onClick = {
            isDeletingAccount = true
            viewModel.deleteAccountAndData(
              onDeleted = {
                isDeletingAccount = false
                showDeleteAccountConfirm = false
                onSignOut()
              },
              onRequireReauth = {
                isDeletingAccount = false
                showDeleteAccountConfirm = false
                onSignOut()
              },
            )
          },
        ) {
          Text(if (isDeletingAccount) "Deleting…" else "Delete Forever")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !isDeletingAccount,
          onClick = { showDeleteAccountConfirm = false },
        ) {
          Text("Cancel")
        }
      },
    )
  }

  if (showUgcTermsDialog) {
    AlertDialog(
      onDismissRequest = { showUgcTermsDialog = false },
      title = { Text("Community Guidelines") },
      text = {
        Text(
          "By sharing catch reports, you agree not to post abusive, harassing, spam, or illegal content. Reports are reviewed and users may be blocked or removed."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            ugcPrefs.edit().putBoolean("community_terms_accepted", true).apply()
            ugcTermsAccepted = true
            showUgcTermsDialog = false
            onOpenLogCatch()
          }
        ) {
          Text("I Agree & Continue")
        }
      },
      dismissButton = {
        TextButton(onClick = { showUgcTermsDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  reportTargetPost?.let { target ->
    AlertDialog(
      onDismissRequest = { reportTargetPost = null },
      title = { Text("Report Catch Post?") },
      text = {
        Text("Report ${target.anglerName}'s ${target.speciesName} post for spam, abuse, or inaccurate content?")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.reportContent(
              targetType = "community_post",
              targetId = target.id,
              targetAuthorId = target.authorId,
              reason = "User reported community post",
            )
            reportTargetPost = null
          }
        ) {
          Text("Submit Report")
        }
      },
      dismissButton = {
        TextButton(onClick = { reportTargetPost = null }) {
          Text("Cancel")
        }
      },
    )
  }

  blockTargetPost?.let { target ->
    AlertDialog(
      onDismissRequest = { blockTargetPost = null },
      title = { Text("Block ${target.anglerName}?") },
      text = {
        Text("You will no longer see posts from ${target.anglerName} in your community feed.")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.blockUser(target.authorId)
            blockTargetPost = null
          }
        ) {
          Text("Block User")
        }
      },
      dismissButton = {
        TextButton(onClick = { blockTargetPost = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun OptionalGoogleSignInCard(
  title: String,
  body: String,
  isSigningIn: Boolean,
  signInError: String?,
  onSignIn: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (signInError != null) {
        Text(
          text = signInError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Button(
        onClick = onSignIn,
        enabled = !isSigningIn,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("optional_google_sign_in_btn"),
      ) {
        if (isSigningIn) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(Modifier.width(8.dp))
          Text("Signing in…")
        } else {
          Text("Sign in with Google (Optional)")
        }
      }
    }
  }
}

@Composable
private fun SustainabilitySummaryCard(analytics: PersonalAnalytics) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("community_sustainability_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Conservation & Achievement Progress",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      Text(
        text =
          "${analytics.releaseRatePercent}% Catch & Release (${analytics.releasedCount} released • ${analytics.keptCount} kept) • ${analytics.speciesCount} species logged • ${analytics.earnedBadges.count { it.unlocked }}/${analytics.earnedBadges.size} badges unlocked.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
private fun AchievementBadgeCard(badge: AnglerBadge) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (badge.unlocked) MaterialTheme.colorScheme.surface
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
      ),
    border =
      BorderStroke(
        if (badge.unlocked) 1.dp else 0.5.dp,
        if (badge.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
      ),
    modifier = Modifier.fillMaxWidth().testTag("badge_card_${badge.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color =
          if (badge.unlocked) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(
          imageVector = if (badge.unlocked) Icons.Rounded.EmojiEvents else Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint =
            if (badge.unlocked) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
          modifier = Modifier.padding(10.dp).size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = badge.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = badge.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        color =
          if (badge.unlocked) MaterialTheme.colorScheme.secondaryContainer
          else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = if (badge.unlocked) "Unlocked" else "Locked",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color =
            if (badge.unlocked) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun PersonalStandingCard(
  anglerName: String,
  analytics: PersonalAnalytics,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Your Season Record • $anglerName",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            "${analytics.totalCatches} catches • PB: ${analytics.personalBestWeightLbs?.let { "$it lb" } ?: "—"} • ${analytics.releaseRatePercent}% C&R",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
      Icon(
        Icons.Rounded.EmojiEvents,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
      )
    }
  }
}

private fun decodePhotoBase64OrNull(photoBase64: String?): ImageBitmap? {
  if (photoBase64.isNullOrBlank()) return null
  return try {
    val bytes = Base64.decode(photoBase64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
  } catch (_: Exception) {
    null
  }
}

@Composable
private fun LeaderboardRowCard(
  rank: Int,
  entry: LeaderboardEntry,
) {
  val thumbBitmap = remember(entry.anglerName, entry.samplePhotoBase64) {
    decodePhotoBase64OrNull(entry.samplePhotoBase64)
  }
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth().testTag("leaderboard_rank_$rank"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color =
          when (rank) {
            1 -> MaterialTheme.colorScheme.primaryContainer
            2 -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
          },
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(
          text = "#$rank",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
      if (thumbBitmap != null) {
        Image(
          bitmap = thumbBitmap,
          contentDescription = "${entry.anglerName} catch photo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = entry.anglerName,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        val details =
          buildList {
            add("${entry.catches} catches")
            entry.heaviestLbs?.let { add("PB ${it} lb") }
            add("${entry.releasedCount} C&R")
            if (entry.topWaterBody.isNotBlank()) add(entry.topWaterBody)
          }.joinToString(" • ")
        Text(
          text = details,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = "${entry.totalLikes} ♥",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun CommunityPostCard(
  post: CommunityCatchPost,
  currentUserId: String,
  onToggleLike: () -> Unit,
  onDelete: () -> Unit,
  onReport: () -> Unit,
  onBlockAuthor: () -> Unit,
) {
  val isMine = post.authorId == currentUserId
  val likedByMe = currentUserId in post.likedBy
  val isReleased = post.isCatchAndRelease()
  val cleanNotes = post.displayNotes()
  val catchBitmap = remember(post.id, post.photoBase64) { decodePhotoBase64OrNull(post.photoBase64) }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("community_post_${post.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (catchBitmap != null) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Image(
            bitmap = catchBitmap,
            contentDescription = "Scrubbed catch photo of ${post.speciesName}",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(14.dp))
                .testTag("community_post_photo_${post.id}"),
          )
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = "EXIF Scrubbed",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = post.anglerName,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            if (post.verifiedCatch) {
              Icon(
                Icons.Rounded.Verified,
                contentDescription = "Verified photo catch",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp),
              )
            }
            Surface(
              color =
                if (isReleased) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = if (isReleased) "C&R" else "Kept",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                  if (isReleased) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = post.speciesName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        }
        val sizeStr =
          listOfNotNull(
            post.weightLbs?.let { "${it} lb" },
            post.lengthIn?.let { "${it} in" },
          ).joinToString(" • ")
        if (sizeStr.isNotBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(50),
          ) {
            Text(
              text = sizeStr,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp),
          )
          val coordLabel =
            if (post.coordinateFuzzed) "Fuzzed: ${formatCoords(post.fuzzedLat, post.fuzzedLon)}"
            else formatCoords(post.fuzzedLat, post.fuzzedLon)
          Text(
            text = "${post.regionLabel} ($coordLabel)",
            style = MaterialTheme.typography.bodySmall,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = formatCatchDate(post.caughtAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      WaterConditionPills(deepWater = post.deepWater, hasSeaweed = post.hasSeaweed)

      if (post.weatherSummary.isNotBlank()) {
        Text(
          text = post.weatherSummary,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      RigDetailsBlock(
        rod = post.rod,
        reel = post.reel,
        line = post.line,
        lure = post.lure,
      )

      if (cleanNotes.isNotBlank()) {
        Text(text = cleanNotes, style = MaterialTheme.typography.bodyMedium)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color =
            if (likedByMe) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          shape = RoundedCornerShape(50),
          onClick = onToggleLike,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (likedByMe) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = "Like catch report",
              tint = if (likedByMe) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "${post.likesCount}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
        if (isMine) {
          IconButton(onClick = onDelete) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = "Delete your post",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        } else {
          Row {
            IconButton(onClick = onReport) {
              Icon(
                Icons.Rounded.Flag,
                contentDescription = "Report post",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = onBlockAuthor) {
              Icon(
                Icons.Rounded.Block,
                contentDescription = "Block user",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
