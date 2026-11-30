package com.sena.cold_day.core.modules.ot.infrastructure.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Los ids son el contrato con la app (core/push.ts): cambiar uno sin el otro deja el push sin sonido. */
class CanalPushTest {

    @Test
    void idsCoincidenConLaApp() {
        assertEquals(
                List.of("ot_nueva_tec_v2", "ot_update_tec_v2", "ot_nueva_cli_v2", "ot_update_cli_v2",
                        "insumo_nuevo_prov_v2"),
                Arrays.stream(CanalPush.values()).map(CanalPush::id).toList());
    }
}
