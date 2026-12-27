package org.duckcatmine.apocalypse.loot;

import java.util.Random;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.duckcatmine.apocalypse.loot.LootRules.Reserve.*;

class CityMapLootTest {
    @Test void commonInLivingRoomsAndBedroomsAndOnlyInAvailableSlots() {
        var random=new Random(4242);
        for(var place:PlaceType.values()) {
            int found=0;
            for(int i=0;i<1000;i++)
                if(LootRules.cityMap(place,NONE,1,random)) found++;
            if(place==PlaceType.HOUSE || place==PlaceType.BEDROOM)
                assertTrue(found>=450 && found<=550,place.name());
            else assertEquals(0,found,place.name());
        }
        for(int i=0;i<100;i++) {
            assertFalse(LootRules.cityMap(PlaceType.HOUSE,CELLAR,4,random));
            assertFalse(LootRules.cityMap(PlaceType.BEDROOM,LOFT,0,random));
        }
    }
}
