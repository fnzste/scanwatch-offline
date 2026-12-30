package space.stecher.scanwatch.wpp

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/** Pairing keys and challenge-response (PROTOCOL.md §4). */
object Auth {
    /** answer = SHA1(challenge ‖ mac_ascii ‖ klSecret_ascii) – app `n6w.f`. */
    fun challengeAnswer(challenge: ByteArray, mac: String, klSecret: String): ByteArray =
        MessageDigest.getInstance("SHA-1").digest(challenge + mac.toByteArray() + klSecret.toByteArray())
}

data class PairingKeys(
    val mac: String,          // MAC reported by the watch (ProbeChallenge.mac / ProbeReply.mac)
    val accountId: Long,      // AccountKey.id / TrackerUser.id (u32)
    val klSecret: String,     // AccountKey.secret = UserSecret = challenge secret
    val advKey: String,       // AdvKey.secret
) {
    fun toJson(): String = JSONObject().put("mac", mac).put("account_id", accountId)
        .put("kl_secret", klSecret).put("adv_key", advKey).toString()

    companion object {
        /** Accepts the prototype's secrets/<addr>.json as well. */
        fun fromJson(json: String): PairingKeys = JSONObject(json).let {
            PairingKeys(it.getString("mac").lowercase(), it.getLong("account_id"),
                it.getString("kl_secret"), it.getString("adv_key"))
        }

        fun generate(mac: String): PairingKeys {
            val rnd = SecureRandom()
            fun hex(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }.toHex()
            return PairingKeys(mac.lowercase(), (rnd.nextInt(Int.MAX_VALUE - 1) + 1).toLong(), hex(16), hex(16))
        }
    }
}
