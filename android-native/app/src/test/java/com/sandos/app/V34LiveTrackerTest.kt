package com.sandos.app

import com.sandos.app.data.LiveFrame
import com.sandos.app.data.Order
import com.sandos.app.data.RiderLocation
import com.sandos.app.data.SandosJson
import com.sandos.app.data.features.FeatureSettings
import com.sandos.app.domain.features.AT_DOOR_METRES
import com.sandos.app.domain.features.ARRIVING_SOON_METRES
import com.sandos.app.domain.features.ArrivalStage
import com.sandos.app.domain.features.CameraFollow
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.RIDER_GLIDE_MS
import com.sandos.app.domain.features.RIDER_POLL_MS
import com.sandos.app.domain.features.RiderMapPhase
import com.sandos.app.domain.features.arrivalStage
import com.sandos.app.domain.features.bearingBetween
import com.sandos.app.domain.features.cameraTargets
import com.sandos.app.domain.features.easeInOut
import com.sandos.app.domain.features.etaMinutes
import com.sandos.app.domain.features.etaPill
import com.sandos.app.domain.features.glideFrame
import com.sandos.app.domain.features.glidePath
import com.sandos.app.domain.features.kmLabel
import com.sandos.app.domain.features.lerpBearing
import com.sandos.app.domain.features.lineLengthMetres
import com.sandos.app.domain.features.metresBetween
import com.sandos.app.domain.features.normalizeBearing
import com.sandos.app.domain.features.projectOntoRoute
import com.sandos.app.domain.features.radarRing
import com.sandos.app.domain.features.riderFixOf
import com.sandos.app.domain.features.riderMapPhase
import com.sandos.app.domain.features.roadBearingAt
import com.sandos.app.domain.features.shortestArcDelta
import com.sandos.app.domain.features.simulatedRiderPoint
import com.sandos.app.domain.features.splitRoute
import com.sandos.app.domain.features.withRiderFix
import com.sandos.app.i18n.tr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.4.0 live tracker: bearing, road slicing, glide, ETA pill, rider visibility and live fixes. */
class V34LiveTrackerTest {
    // Kitchen → ~2.2 km north → ~2.2 km east (the drop).
    private val kitchen = MapPoint(12.90, 80.20)
    private val corner = MapPoint(12.92, 80.20)
    private val drop = MapPoint(12.92, 80.22)
    private val road = listOf(kitchen, corner, drop)

    private fun near(expected: Double, actual: Double, tolerance: Double) =
        assertTrue("expected $expected ± $tolerance but was $actual", kotlin.math.abs(expected - actual) <= tolerance)

    /* ── Bearing ── */

    @Test fun bearingsAreNormalisedAndPointTheRightWay() {
        assertEquals(350.0, normalizeBearing(-10.0), 1e-9)
        assertEquals(10.0, normalizeBearing(370.0), 1e-9)
        near(0.0, bearingBetween(kitchen, corner), 0.01)
        near(90.0, bearingBetween(corner, drop), 0.05)
        near(180.0, bearingBetween(corner, kitchen), 0.01)
    }

    @Test fun bearingTurnsTheShortWayAcrossNorth() {
        assertEquals(20.0, shortestArcDelta(350.0, 10.0), 1e-9)
        assertEquals(-20.0, shortestArcDelta(10.0, 350.0), 1e-9)
        assertEquals(0.0, lerpBearing(350.0, 10.0, 0.5), 1e-9)
        assertEquals(355.0, lerpBearing(350.0, 10.0, 0.25), 1e-9)
        assertEquals(0.0, lerpBearing(355.0, 5.0, 0.5), 1e-9)
        assertEquals(5.0, lerpBearing(355.0, 15.0, 0.5), 1e-9)
        assertEquals(10.0, lerpBearing(350.0, 10.0, 1.0), 1e-9)
        assertEquals(180.0, shortestArcDelta(0.0, 180.0), 1e-9)
        // Never the long way round: every step stays within the 20° arc.
        for (i in 0..10) {
            val b = lerpBearing(350.0, 10.0, i / 10.0)
            assertTrue("$b", b >= 350.0 || b <= 10.0)
        }
    }

    /* ── Road slicing ── */

    @Test fun projectionSnapsAFixToTheRoad() {
        val fix = MapPoint(12.91, 80.2001) // ~11 m east of the first leg, halfway up
        val p = projectOntoRoute(road, fix)!!
        assertEquals(0, p.index)
        near(0.5, p.fraction, 0.01)
        assertTrue(p.onRoad)
        near(metresBetween(kitchen, corner) / 2, p.alongMetres, 15.0)
        assertFalse(projectOntoRoute(road, MapPoint(12.91, 80.21))!!.onRoad) // ~1 km off the road
    }

    @Test fun roadIsSplitIntoCoveredTrailAndShrinkingRemainder() {
        val total = lineLengthMetres(road)
        val start = splitRoute(road, MapPoint(12.905, 80.20))
        val later = splitRoute(road, MapPoint(12.92, 80.21))
        // Covered runs kitchen → rider, remaining rider → drop, and they meet at the rider.
        assertEquals(kitchen, start.covered.first())
        assertEquals(drop, start.remaining.last())
        assertEquals(start.covered.last(), start.remaining.first())
        near(total, lineLengthMetres(start.covered) + start.remainingMetres, 2.0)
        // The bright road ahead shrinks as the rider rides on.
        assertTrue(later.remainingMetres < start.remainingMetres)
        near(metresBetween(MapPoint(12.92, 80.21), drop), later.remainingMetres, 2.0)
        assertTrue(later.covered.contains(corner))
        assertFalse(later.remaining.contains(corner))
    }

    @Test fun anOffRouteRiderStillCountsTheHopBackToTheRoad() {
        val off = MapPoint(12.91, 80.205) // ~540 m east of the first leg
        val split = splitRoute(road, off)
        assertEquals(off, split.remaining.first())
        assertTrue(split.remainingMetres > metresBetween(MapPoint(12.91, 80.20), corner) + metresBetween(corner, drop))
    }

    /* ── Glide ── */

    @Test fun riderGlidesAlongTheRoadAroundCornersNeverStraightThroughThem() {
        val from = MapPoint(12.915, 80.20)
        val to = MapPoint(12.92, 80.205)
        val path = glidePath(road, from, to)
        assertEquals(listOf(from, corner, to), path)
        val mid = glideFrame(path, 0.5)!!
        // Halfway by distance is at the corner (the legs are ~556 m and ~542 m), not on the diagonal shortcut.
        near(0.0, metresBetween(mid.point, corner), 15.0)
        assertTrue(metresBetween(glideFrame(listOf(from, to), 0.5)!!.point, corner) > 300.0)
        near(0.0, glideFrame(path, 0.25)!!.bearing!!, 0.5)
        near(90.0, glideFrame(path, 0.75)!!.bearing!!, 0.5)
        assertEquals(to, glideFrame(path, 1.0)!!.point)
        assertTrue(RIDER_GLIDE_MS in 1_500..2_000)
    }

    @Test fun offRouteOrBackwardFixesGlideStraight() {
        val back = glidePath(road, MapPoint(12.92, 80.21), MapPoint(12.91, 80.20))
        assertEquals(2, back.size)
        val off = glidePath(road, MapPoint(12.91, 80.21), MapPoint(12.915, 80.21))
        assertEquals(2, off.size)
        assertEquals(0.0, easeInOut(0.0), 1e-9)
        assertEquals(1.0, easeInOut(1.0), 1e-9)
        assertEquals(0.5, easeInOut(0.5), 1e-9)
        near(90.0, roadBearingAt(road, MapPoint(12.92, 80.21))!!, 0.1)
    }

    /* ── ETA pill ── */

    @Test fun etaPillGoesArrivingInThenSoonThenAtTheDoor() {
        val en = etaPill(RiderMapPhase.LIVE_GPS, 2_450.0, null)
        assertEquals("live.arrivingIn", en.key)
        assertTrue(en.live)
        assertEquals(listOf("n" to 8, "km" to "2.5"), en.args)
        assertEquals("Arriving in 8 mins · 2.5 km", tr("en", en.key, *en.args.toTypedArray()))
        // The server's live ETA wins over the estimate.
        assertEquals("n" to 6, etaPill(RiderMapPhase.LIVE_GPS, 2_450.0, 6).args.first())
        assertEquals("live.arrivingSoon", etaPill(RiderMapPhase.LIVE_GPS, ARRIVING_SOON_METRES - 1, 4).key)
        assertEquals("live.atDoor", etaPill(RiderMapPhase.ROUTE_ACTIVE, AT_DOOR_METRES - 1, 1).key)
        assertEquals(ArrivalStage.EN_ROUTE, arrivalStage(300.0))
        assertEquals(ArrivalStage.ARRIVING_SOON, arrivalStage(60.0))
        assertEquals(ArrivalStage.AT_DOOR, arrivalStage(59.9))
        assertEquals(1, etaMinutes(10.0, null))
        assertEquals("0.3", kmLabel(299.0))
        assertEquals("12.0", kmLabel(11_998.0))
    }

    @Test fun shrinkingDistanceWalksThroughEveryStage() {
        val keys = listOf(MapPoint(12.905, 80.20), MapPoint(12.92, 80.218), MapPoint(12.92, 80.2197)).map { rider ->
            etaPill(RiderMapPhase.LIVE_GPS, splitRoute(road, rider).remainingMetres, null).key
        }
        assertEquals(listOf("live.arrivingIn", "live.arrivingSoon", "live.atDoor"), keys)
    }

    @Test fun beforeDispatchThePillSaysWhatTheKitchenIsDoing() {
        val prep = etaPill(RiderMapPhase.KITCHEN_PREPPING, null, 12)
        assertEquals("map.kitchenPrepping", prep.key)
        assertFalse(prep.live)
        assertEquals("map.awaitingRider", etaPill(RiderMapPhase.AWAITING_RIDER, 900.0, 5).key)
    }

    /* ── Rider visibility ── */

    @Test fun riderIsHiddenBeforeDispatchEvenWithAFix() {
        val fix = RiderLocation(12.91, 80.20)
        for (status in listOf("NEW", "PREPARING", "READY")) {
            val phase = riderMapPhase(Order(id = 1, status = status, riderLocation = fix, deliveryPartnerName = "Karthik"))
            assertFalse("$status shows a rider", phase.showRider)
        }
        assertEquals(RiderMapPhase.LIVE_GPS, riderMapPhase(Order(id = 1, status = "OUT_FOR_DELIVERY", riderLocation = fix)))
        assertEquals(RiderMapPhase.ROUTE_ACTIVE, riderMapPhase(Order(id = 1, status = "OUT_FOR_DELIVERY")))
        assertTrue(riderMapPhase(Order(id = 1, status = "OUT_FOR_DELIVERY")).showRider)
    }

    /* ── Live fixes ── */

    @Test fun bareRiderLocationFrameMovesOnlyAnOrderOutForDelivery() {
        val frame = SandosJson.decodeFromString(
            LiveFrame.serializer(),
            """{"event":"RIDER_LOCATION","type":"RIDER_LOCATION","orderId":7,"token":"S-007","lat":12.91,"lng":80.2,"at":"2026-12-14T12:00:00+00:00","etaMins":4}""",
        )
        assertEquals("RIDER_LOCATION", frame.kind)
        val fix = riderFixOf(frame)!!
        val out = withRiderFix(Order(id = 7, status = "OUT_FOR_DELIVERY", etaMins = 9), fix, frame.etaMins)
        assertEquals(12.91, out.riderLocation!!.lat, 1e-9)
        assertEquals(4, out.etaMins)
        val prepping = Order(id = 7, status = "PREPARING")
        assertNull(withRiderFix(prepping, fix, 4).riderLocation)
        assertNull(riderFixOf(frame.copy(lat = 0.0, lng = 0.0)))
        assertEquals(3_000L, RIDER_POLL_MS)
    }

    /* ── Camera, preview, halo ── */

    @Test fun cameraFollowsUntilTheCustomerMovesTheMapThenWaitsForRecenter() {
        val follow = CameraFollow()
        assertTrue(follow.following)
        follow.onUserGesture()
        assertFalse(follow.following)
        follow.onRecenter()
        assertTrue(follow.following)
        val rider = MapPoint(12.915, 80.20)
        assertEquals(listOf(rider, drop), cameraTargets(kitchen, drop, road, rider))
        assertTrue(cameraTargets(kitchen, drop, road, null).containsAll(listOf(kitchen, drop)))
    }

    @Test fun simulatedRiderIsOffByDefaultAndRidesTheRoad() {
        assertFalse(FeatureSettings().simulatedRiderPreview)
        val a = simulatedRiderPoint(road, 0)!!
        val b = simulatedRiderPoint(road, 30_000)!!
        assertTrue(projectOntoRoute(road, a)!!.onRoad)
        assertTrue(projectOntoRoute(road, b)!!.alongMetres > projectOntoRoute(road, a)!!.alongMetres)
        assertNotNull(simulatedRiderPoint(road, 61_000))
        assertNull(simulatedRiderPoint(emptyList(), 0))
        val (r0, a0) = radarRing(0.0, 100.0)
        val (r1, a1) = radarRing(1.0, 100.0)
        assertEquals(0.0, r0, 1e-9)
        assertEquals(100.0, r1, 1e-9)
        assertTrue(a0 > a1)
    }

    @Test fun everyLiveTrackerStringHasBothLanguagesWithMatchingPlaceholders() {
        val keys = listOf(
            "live.badge", "live.arrivingIn", "live.arrivingSoon", "live.atDoor", "live.expand", "live.collapse",
            "live.followPaused", "live.simulated", "server.simulateRider", "server.simulateRiderHint",
        )
        for (key in keys) {
            val en = tr("en", key, "n" to 5, "km" to "1.2")
            val ta = tr("ta", key, "n" to 5, "km" to "1.2")
            assertFalse(key, en == key || ta == key)
            assertFalse(key, en.contains("{") || ta.contains("{"))
        }
    }
}
