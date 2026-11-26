package com.tripperwipper.app.routing

import com.tripperwipper.app.protocol.TripperIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeRoutingEngineTest {

    @Test
    fun `parses mock OSRM json into navigation route with steps and icons`() {
        val mockJson = """
            {
              "code": "Ok",
              "routes": [
                {
                  "geometry": {
                    "coordinates": [
                      [77.5946, 12.9716],
                      [77.5950, 12.9720],
                      [77.6000, 12.9800]
                    ],
                    "type": "LineString"
                  },
                  "legs": [
                    {
                      "steps": [
                        {
                          "distance": 350,
                          "duration": 45,
                          "name": "MG Road",
                          "maneuver": {
                            "type": "turn",
                            "modifier": "right",
                            "location": [77.5946, 12.9716]
                          }
                        },
                        {
                          "distance": 800,
                          "duration": 90,
                          "name": "Brigade Road",
                          "maneuver": {
                            "type": "turn",
                            "modifier": "left",
                            "location": [77.5950, 12.9720]
                          }
                        },
                        {
                          "distance": 0,
                          "duration": 0,
                          "name": "Destination",
                          "maneuver": {
                            "type": "arrive",
                            "location": [77.6000, 12.9800]
                          }
                        }
                      ]
                    }
                  ],
                  "distance": 1150,
                  "duration": 135
                }
              ]
            }
        """.trimIndent()

        val route = FreeRoutingEngine.parseOsrmRouteJson(mockJson)

        assertEquals(1150, route.totalDistanceMeters)
        assertEquals(135, route.totalDurationSeconds)
        assertEquals(3, route.steps.size)
        assertEquals(3, route.polyline.size)

        val step1 = route.steps[0]
        assertEquals(TripperIcon.TURN_RIGHT, step1.icon)
        assertTrue(step1.instruction.contains("MG Road"))
        assertEquals(350, step1.distanceMeters)

        val step2 = route.steps[1]
        assertEquals(TripperIcon.TURN_LEFT, step2.icon)
        assertTrue(step2.instruction.contains("Brigade Road"))

        val step3 = route.steps[2]
        assertEquals(TripperIcon.DESTINATION, step3.icon)
    }

    @Test
    fun `parses Nominatim geocoding json into geocoded places`() {
        val mockNominatim = """
            [
              {
                "place_id": 123456,
                "lat": "13.1986",
                "lon": "77.7066",
                "display_name": "Kempegowda International Airport, Devanahalli, Bengaluru, Karnataka, India",
                "name": "Kempegowda International Airport"
              },
              {
                "place_id": 654321,
                "lat": "12.9716",
                "lon": "77.5946",
                "display_name": "MG Road, Bengaluru, Karnataka, India",
                "name": "MG Road"
              }
            ]
        """.trimIndent()

        val places = FreeRoutingEngine.parseNominatimJson(mockNominatim)
        assertEquals(2, places.size)

        val p1 = places[0]
        assertEquals("Kempegowda International Airport", p1.shortName)
        assertEquals(13.1986, p1.lat, 0.0001)
        assertEquals(77.7066, p1.lng, 0.0001)

        val p2 = places[1]
        assertEquals("MG Road", p2.shortName)
        assertEquals(12.9716, p2.lat, 0.0001)
        assertEquals(77.5946, p2.lng, 0.0001)
    }

    @Test
    fun `handles floating point distance and duration from real world OSRM`() {
        val realOsrmJson = """
            {
              "code": "Ok",
              "routes": [
                {
                  "geometry": {
                    "coordinates": [
                      [77.003852, 28.455092],
                      [77.0957, 28.496982]
                    ],
                    "type": "LineString"
                  },
                  "legs": [
                    {
                      "steps": [
                        {
                          "distance": 168.6,
                          "duration": 21.7,
                          "name": "Pataudi Road",
                          "maneuver": {
                            "type": "turn",
                            "modifier": "straight",
                            "location": [77.003852, 28.455092]
                          }
                        }
                      ]
                    }
                  ],
                  "distance": 12969.2,
                  "duration": 1047.1
                }
              ]
            }
        """.trimIndent()

        val route = FreeRoutingEngine.parseOsrmRouteJson(realOsrmJson)
        assertEquals(12969, route.totalDistanceMeters)
        assertEquals(1047, route.totalDurationSeconds)
        assertEquals(1, route.steps.size)
        assertEquals(169, route.steps[0].distanceMeters)
    }

    @Test
    fun `calculates proximity distance and formats distance strings`() {
        val dist = FreeRoutingEngine.calculateDistanceMeters(28.4551, 77.0038, 28.4968, 77.0961)
        assertTrue("Distance should be around 10km", dist in 8_000..12_000)

        val placeClose = GeocodedPlace("Test", "Test", 0.0, 0.0, 450)
        assertEquals("450 m away", placeClose.formattedDistance())

        val placeFar = GeocodedPlace("Test", "Test", 0.0, 0.0, 3200)
        assertEquals("3.2 km away", placeFar.formattedDistance())
    }
}
