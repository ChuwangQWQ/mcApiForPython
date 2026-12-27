package com.pycraft.client.render;

import java.util.List;

public record Scene(List<SceneElement> elements) {
    public Scene {
        elements = List.copyOf(elements);
    }
}
