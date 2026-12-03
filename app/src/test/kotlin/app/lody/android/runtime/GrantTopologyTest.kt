package app.lody.android.runtime
import app.lody.android.cloud.StreamAccess
import org.junit.Assert.*
import org.junit.Test
class GrantTopologyTest {
 private fun access(suffix: String?) = StreamAccess("workspace","https://api.example.org",suffix)
 private fun grant(gateway: String = "https://api.example.org", suffix: String? = null) =
  ShortLivedGrant("token",gateway,600,shardHostSuffix=suffix)
 @Test fun matchingGatewayAndShardSuffixKeepTheRunningRuntime() {
  assertFalse(grantChangesTopology(access("streams.example.org"),grant(suffix="streams.example.org")))
  assertFalse(grantChangesTopology(access(null),grant()))
 }
 @Test fun normalizedGatewayAndShardSuffixStillMatch() {
  assertFalse(grantChangesTopology(access("streams.example.org"),grant(gateway="https://API.Example.ORG/",suffix="Streams.Example.ORG")))
 }
 @Test fun rotatedOrNewShardSuffixRequiresANewRuntime() {
  assertTrue(grantChangesTopology(access("a.example.org"),grant(suffix="b.example.org")))
  assertTrue(grantChangesTopology(access(null),grant(suffix="streams.example.org")))
  assertTrue(grantChangesTopology(access("streams.example.org"),grant()))
 }
 @Test fun invalidShardSuffixesOnBothSidesDoNotForceAReselect() {
  assertFalse(grantChangesTopology(access("bad..example.org"),grant(suffix="localhost")))
 }
 @Test fun changedGatewayRequiresANewRuntime() {
  assertTrue(grantChangesTopology(access("streams.example.org"),grant(gateway="https://other.example.org",suffix="streams.example.org")))
 }
}
