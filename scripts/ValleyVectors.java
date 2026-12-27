package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import com.google.gson.Gson;

/** Run with the compiled plugin and Paper libraries on the classpath. No world access. */
public final class ValleyVectors {
    public static void main(String[] args) {
        var plan = ValleyRoads.PLAN;
        var data = new LinkedHashMap<String, List<int[]>>();
        var roads = new ArrayList<int[]>();
        for (var link : plan.links) {
            roads.add(new int[]{link.east() ? 1 : 0, link.start(), link.end(),
                    link.from(), link.to(), link.bend()});
        }
        data.put("roads", roads);
        var plots = new ArrayList<int[]>();
        for (var site : plan.sites.all)
            plots.add(new int[]{site.x(), site.z(), site.radius()});
        data.put("plots", plots);
        System.out.println(new Gson().toJson(data));
    }
}
