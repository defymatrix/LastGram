/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.badges

import android.widget.FrameLayout
import com.exteragram.messenger.api.ApiController
import com.exteragram.messenger.api.db.ExteraDatabase
import com.exteragram.messenger.api.dto.BadgeDTO
import com.exteragram.messenger.api.dto.ProfileDTO
import com.exteragram.messenger.api.model.ProfileStatus
import com.exteragram.messenger.badges.source.ApiBadgeSource
import com.exteragram.messenger.components.supporter.SupporterEnterFrom
import com.exteragram.messenger.utils.backgroundScope
import com.exteragram.messenger.utils.chats.ChatUtils
import com.exteragram.messenger.utils.network.RemoteUtils
import com.exteragram.messenger.utils.text.LocaleUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.BulletinFactory
import java.util.function.Consumer

object BadgesController {

    private const val NAME_PLACEHOLDER = "{name}"

    val DEV_BADGE = BadgeDTO(5359407509327085568L, null)
    val SUPPORTER_BADGE = BadgeDTO(5391059537102927631L, null)
    val TRUSTED_BADGE = BadgeDTO(5452008215409629764L, null)

    // Only the separate signed LastGram registry can supply cosmetic badges.
    // Never restore upstream profile caches or turn display roles into privileges.
    fun onProfilesSynced(profiles: List<ProfileDTO>) = Unit

    @JvmOverloads
    fun getBadge(obj: TLObject? = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): BadgeDTO? =
        if (obj is TLRPC.User) LastGramSupporters.inlineBadge(obj) else null

    @JvmOverloads
    fun hasBadge(obj: TLObject = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean = false

    fun isSupporter(id: Long): Boolean = false
    fun getNumber(id: Long): Int? = null

    @JvmStatic
    fun getNumber(peer: TLObject?): Int? = null

    @JvmStatic
    fun formatNumber(number: Int): String = "#$number"

    fun isTrusted(id: Long): Boolean = false
    fun isExtera(id: Long): Boolean = false
    fun isExtera(chat: TLRPC.Chat?): Boolean = false
    fun getDefaultBadge(peer: TLObject?): BadgeDTO? = null
    fun getCustomBadgeId(peer: TLObject?): Long = 0L

    fun shouldUseSecondaryBadgeSlot(user: TLRPC.User?, badge: BadgeDTO? = getBadge(user)): Boolean = false
    fun getSecondaryBadge(user: TLRPC.User?): BadgeDTO? = null

    @JvmOverloads
    fun canChangeBadge(user: TLRPC.User = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean = false

    fun canChangeBadge(id: Long): Boolean = false

    fun updateBadge(badge: BadgeDTO?, callback: Consumer<String?>) {
        AndroidUtilities.runOnUIThread { callback.accept(null) }
    }

    @JvmOverloads
    fun isDeveloper(user: TLRPC.User = UserConfig.getInstance(UserConfig.selectedAccount).currentUser): Boolean = false

    fun hasCustomBadge(peer: TLObject?): Boolean = false

    private fun peerId(peer: TLObject?): Long? = when (peer) {
        is TLRPC.User -> peer.id
        is TLRPC.Chat -> peer.id
        else -> null
    }

    @JvmOverloads
    fun openProfileBadge(
        fragment: BaseFragment,
        user: TLRPC.User?,
        resourcesProvider: Theme.ResourcesProvider?,
        enterFrom: SupporterEnterFrom? = null
    ) {
        user ?: return
        val badge = getBadge(user) ?: return
        val fallbackText = LocaleController.getString(R.string.LastGramSupporter)
        showBadgeBulletin(
            fragment,
            badge,
            formatBadgeText(badge, UserObject.getUserName(user), fallbackText),
            resourcesProvider,
            fragment.currentAccount,
            null,
            null
        )
    }

    @JvmOverloads
    fun showBadgeBulletin(
        fragment: BaseFragment,
        chat: TLRPC.Chat?,
        resourcesProvider: Theme.ResourcesProvider? = fragment.getResourceProvider(),
        account: Int = fragment.getCurrentAccount(),
        containerLayout: FrameLayout? = null,
        showButton: Boolean? = null
    ) {
        chat ?: return
        val badge = getBadge(chat) ?: return
        showBadgeBulletin(fragment, badge, chat, resourcesProvider, account, containerLayout, showButton)
    }

    @JvmOverloads
    fun showBadgeBulletin(
        fragment: BaseFragment,
        badge: BadgeDTO,
        chat: TLRPC.Chat?,
        resourcesProvider: Theme.ResourcesProvider? = fragment.getResourceProvider(),
        account: Int = fragment.getCurrentAccount(),
        containerLayout: FrameLayout? = null,
        showButton: Boolean? = null
    ) {
        chat ?: return
        val isExtera = isExtera(chat)
        val isTrusted = isTrusted(chat.id)
        val fallbackText = if (isExtera) {
            LocaleController.formatString(R.string.OfficialChannel, chat.title)
        } else if (isTrusted) {
            LocaleController.getString(R.string.PluginSourceTrustedInfo)
        } else {
            LocaleController.formatString(R.string.Supporter, chat.title)
        }
        val text = formatBadgeText(badge, chat.title, fallbackText)
        showBadgeBulletin(fragment, badge, text, resourcesProvider, account, containerLayout, null)
    }

    private fun showBadgeBulletin(
        fragment: BaseFragment,
        badge: BadgeDTO,
        text: CharSequence,
        resourcesProvider: Theme.ResourcesProvider?,
        account: Int,
        containerLayout: FrameLayout?,
        onButton: Runnable?
    ) {
        val bulletinFactory = if (containerLayout != null) {
            BulletinFactory.of(containerLayout, resourcesProvider)
        } else {
            BulletinFactory.of(fragment)
        }
        val bulletin = bulletinFactory.createEmojiBulletin(
            AnimatedEmojiDrawable.findDocument(account, badge.documentId),
            text,
            if (onButton != null) LocaleController.getString(R.string.FragmentUsernameOpen) else null,
            onButton
        )
        if (onButton == null) {
            bulletin.wrapContent()
        }
        bulletin.show()
    }

    @JvmStatic
    fun formatBadgeCaption(text: String, name: String?, fragment: BaseFragment? = null, onClick: Runnable? = null): CharSequence {
        return LocaleUtils.fullyFormatText(text.replace(NAME_PLACEHOLDER, name.orEmpty()), fragment, onClick)
    }

    private fun formatBadgeText(badge: BadgeDTO, name: String?, fallbackText: CharSequence): CharSequence {
        return badge.text?.let { formatBadgeCaption(it, name) } ?: fallbackText
    }
}