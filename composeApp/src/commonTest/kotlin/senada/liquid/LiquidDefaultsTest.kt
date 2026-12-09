package senada.liquid

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import senada.liquid.internal.LiquidScopeImpl

class LiquidDefaultsTest {
    @Test
    fun defaultsMatchSenadaShader() {
        val scope = LiquidScopeImpl()

        assertEquals(0.22f, scope.refraction)
        assertEquals(0.5f, scope.curve)
        assertEquals(0.1f, scope.dispersion)
        assertEquals(0.55f, scope.edge)
        assertEquals(0.dp, scope.frost)
    }
}
