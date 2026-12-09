vec3 tonemap(vec3 x) {
    return x / (vec3(1.0) + x);
}
