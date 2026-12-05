package supersymmetry.api.space.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class SpaceBodyRenderer {

    private final List<SpaceLayer> layers;

    public SpaceBodyRenderer(List<SpaceLayer> layers) {
        this.layers = Collections.unmodifiableList(new ArrayList<>(layers));
    }

    public SpaceBodyRenderer(SpaceLayer... layers) {
        this(Arrays.asList(layers));
    }

    public void render(SpaceRenderContext frame, PlanetRenderContext planet) {
        for (SpaceLayer layer : layers) {
            layer.render(frame, planet);
        }
    }
}
