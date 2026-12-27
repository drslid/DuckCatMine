package org.duckcatmine.apocalypse.radar;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** Offline panel preview. Retain each change of direction and the final pedestrian approach. */
public final class ValleyRoutes {
    record Route(String points, long metres, long walk) {}

    public static void main(String[] args) throws Exception {
        var city = CityLayout.of(4242, true, true, 3);
        var routes = new LinkedHashMap<String, Route>();
        for (var stop : city.stations()) {
            var path = RoadGuide.plan(city, -168, -360, stop.x(), stop.z());
            if (path.isEmpty()) throw new IllegalStateException(stop.name());
            var points = new ArrayList<String>();
            double length = 0;
            int dx = 0, dz = 0;
            for (int i = 1; i < path.size(); i++) {
                var prev = path.get(i - 1);
                var curr = path.get(i);
                int a = curr.x() - prev.x(), b = curr.z() - prev.z();
                if (a != dx || b != dz) points.add(prev.x() + "," + prev.z());
                length += Math.hypot(a, b);
                dx = a;
                dz = b;
            }
            var last = path.getLast();
            points.add(last.x() + "," + last.z());
            routes.put(stop.x() + "," + stop.z(), new Route(String.join(" ", points), Math.round(length),
                    Math.round(last.distance(stop.x() + .5, stop.z() + .5))));
        }
        Files.writeString(Path.of(args[0]), new Gson().toJson(routes) + "\n");
    }
}
