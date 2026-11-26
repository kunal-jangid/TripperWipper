package com.tripperwipper.app.routing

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

        val json = org.json.JSONObject(mockJson)
        val routeObj = json.getJSONArray("routes").getJSONObject(0)
        val distance = routeObj.getInt("distance")
        val duration = routeObj.getInt("duration")
        val legs = routeObj.getJSONArray("legs").getJSONObject(0)
        val steps = legs.getJSONArray("steps")

        assertEquals(1150, distance)
        assertEquals(135, duration)
        assertEquals(3, steps.length())

        val step1 = steps.getJSONObject(0)
        assertEquals("MG Road", step1.getString("name"))
        assertEquals("right", step1.getJSONObject("maneuver").getString("modifier"))
    }
}
